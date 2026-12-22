package app.printnest.print.service

import android.content.Context
import android.graphics.Bitmap
import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.CapabilityResolver
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.Duplex
import app.printnest.core.model.JobState
import app.printnest.core.model.LayoutEngine
import app.printnest.core.model.LinkFactory
import app.printnest.core.model.OutputFormat
import app.printnest.core.model.OutputPlan
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PaperSize
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.SheetSide
import app.printnest.core.model.SizePt
import app.printnest.core.model.SupportedOptions
import app.printnest.print.escpos.EscPosEncoder
import app.printnest.print.escpos.HeadWidth
import app.printnest.print.escpos.TsplEncoder
import app.printnest.print.escpos.ZplEncoder
import app.printnest.print.ipp.IppClient
import app.printnest.print.ipp.IppJobStatus
import app.printnest.print.ipp.IppMapping
import app.printnest.print.ipp.IppStatus
import app.printnest.print.ipp.IppStatusException
import app.printnest.print.net.ErrorMapper
import app.printnest.print.net.LinkRegistry
import app.printnest.print.net.LpdClient
import app.printnest.print.raster.BlankRaster
import app.printnest.print.raster.PageRaster
import app.printnest.print.raster.PclEncoder
import app.printnest.print.raster.PostScriptEncoder
import app.printnest.print.raster.PwgRasterEncoder
import app.printnest.print.raster.RasterJob
import app.printnest.print.raster.SheetBack
import app.printnest.print.raster.UrfEncoder
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRaster
import app.printnest.render.SheetRenderer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Turns one queued job into bytes, sends them, and follows the job on the printer where that is possible. */
@Singleton
class PrintEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gateway: PrinterGateway,
    private val printers: PrinterRepository,
    private val jobs: JobRepository,
) {
    private class Work(
        val job: PrintJob, val printer: Printer, val settings: PrintSettings, val plan: OutputPlan.Send, val pages: PdfPages, val sides: List<SheetSide>,
        val selected: List<Int>, val source: File, val progress: MutableStateFlow<Int>,
    ) {
        /** Copies that the app repeats itself. Zero-based side numbers, null for an empty back. */
        fun repeated(): List<Int?> = LayoutEngine.expandCopies(sides.size, settings.copies, settings.collate, settings.duplex)
    }

    /** Runs the job to its end. Always leaves it in a finished state, also when the coroutine is cancelled. */
    suspend fun run(job: PrintJob) {
        try {
            if (!jobs.move(job.id, JobState.PREPARING)) return
            val printer = printers.byId(job.printerId) ?: throw PrintException(PrintError.PrinterRemoved)
            val live = gateway.reachable(printer.endpoint)
            try {
                val ready = gateway.refresh(printer.copy(endpoint = live))
                print(job, ready)
            } finally {
                gateway.release(printer.endpoint)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { jobs.move(job.id, JobState.CANCELLED) }
            throw e
        } catch (e: PrintException) {
            jobs.move(job.id, JobState.FAILED, e.error)
        } catch (e: IOException) {
            jobs.move(job.id, JobState.FAILED, ErrorMapper.map(e, job.printerName))
        } catch (_: OutOfMemoryError) {
            jobs.move(job.id, JobState.FAILED, PrintError.NotEnoughMemory)
        } catch (e: IllegalStateException) {
            jobs.move(job.id, JobState.FAILED, PrintError.Unexpected(e.message.orEmpty()))
        } catch (e: IllegalArgumentException) {
            jobs.move(job.id, JobState.FAILED, PrintError.Unexpected(e.message.orEmpty()))
        }
    }

    private suspend fun print(job: PrintJob, printer: Printer) {
        val settings = SupportedOptions.forPrinter(printer, job.settings.paper).constrain(job.settings)
        val plan = when (val p = CapabilityResolver.resolve(printer.capabilities, printer.endpoint, settings)) {
            is OutputPlan.NotSupported -> throw PrintException(p.error)
            is OutputPlan.Send -> p
        }
        jobs.setFormat(job.id, if (plan.dpi > 0) "${plan.format.label}, ${plan.dpi} dpi" else plan.format.label)
        val source = File(job.documentPath)
        val pages = withContext(Dispatchers.IO) { PdfPages.open(source) }
        try {
            val sides = LayoutEngine.layout(pages.sizes, settings)
            if (sides.isEmpty()) throw PrintException(PrintError.InvalidPageRange(settings.pageRange))
            val selected = LayoutEngine.selectPages(pages.count, settings)
            coroutineScope {
                val progress = MutableStateFlow(0)
                val total = sides.size * settings.copies
                val watcher = launch { progress.collect { jobs.setProgress(job.id, min(it, total), total) } }
                val work = Work(job, printer, settings, plan, pages, sides, selected, source, progress)
                if (printer.endpoint.isIpp) throughIpp(work) else direct(work)
                watcher.cancel()
                jobs.setProgress(job.id, total, total)
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { pages.close() }
        }
    }

    /** Runs blocking work that ends at once when the job is cancelled, because its connections are closed. */
    private suspend fun <T> sending(registry: LinkRegistry, address: String, block: () -> T): T = coroutineScope {
        val work = async(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (e: IOException) {
                Result.failure(PrintException(ErrorMapper.map(e, address), e))
            } catch (e: PrintException) {
                Result.failure(e)
            }
        }
        try {
            work.await().getOrThrow()
        } catch (e: CancellationException) {
            registry.close()
            throw e
        }
    }

    // ---- IPP ----

    private suspend fun throughIpp(w: Work) {
        val registry = LinkRegistry()
        val client = gateway.client(w.printer, registry.track(gateway.links(w.printer)))
        val address = w.printer.endpoint.displayAddress
        jobs.move(w.job.id, JobState.SENDING)
        val ids = ArrayList<Int>()
        try {
            when (w.plan.format) {
                OutputFormat.PDF -> ids += sending(registry, address) { sendPdf(client, w) }
                OutputFormat.JPEG -> for (index in w.repeated()) {
                    if (index != null) ids += sending(registry, address) { sendJpeg(client, w, w.sides[index]) }
                    w.progress.value++
                }
                else -> ids += sending(registry, address) { sendRaster(client, w) }
            }
            follow(client, ids.last(), w, registry)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { cancelOnPrinter(w.printer, ids) }
            throw e
        }
    }

    private fun sendPdf(client: IppClient, w: Work): Int {
        val untouched = w.settings.keepsOriginalLayout() && !w.settings.borderless && w.selected.all { fits(w.pages.sizes[it], w.settings.paper) } &&
            (w.selected.size == w.pages.count || w.printer.capabilities.pageRanges)
        val printerCopies = w.settings.copies <= w.printer.capabilities.maxCopies
        val copies = if (printerCopies) w.settings.copies else 1
        val file = if (untouched && printerCopies) w.source else File.createTempFile("job", ".pdf", context.cacheDir)
        try {
            if (file != w.source) {
                val sequence = if (printerCopies) w.sides.indices.toList() else w.repeated()
                compose(w, sequence.map { i -> i?.let { w.sides[it] } }, file)
            }
            val attributes = IppMapping.jobAttributes(
                w.settings, w.printer.capabilities, OutputFormat.PDF, copies, w.selected.takeIf { it.size < w.pages.count }, originalPdf = file == w.source,
            )
            return client.printJob(w.job.title, OutputFormat.PDF.mime, attributes) { out ->
                val length = file.length().coerceAtLeast(1)
                var sent = 0L
                file.inputStream().use { input ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        sent += read
                        w.progress.value = (sent * w.sides.size * copies / length).toInt()
                    }
                }
            }
        } finally {
            if (file != w.source) file.delete()
        }
    }

    private fun compose(w: Work, sides: List<SheetSide?>, out: File) {
        try {
            PdfOutput.compose(w.source, sides, out)
        } catch (_: IOException) {
            // Some files open in Android's renderer but not in the PDF library. Pictures of the pages always work.
            PdfOutput.composeAsImages(w.source, sides, out)
        }
    }

    private fun fits(page: SizePt, paper: PaperSize): Boolean {
        val upright = abs(page.width - paper.widthPt) < SAME_PT && abs(page.height - paper.heightPt) < SAME_PT
        val turned = abs(page.height - paper.widthPt) < SAME_PT && abs(page.width - paper.heightPt) < SAME_PT
        return upright || turned
    }

    private fun sendRaster(client: IppClient, w: Work): Int {
        val sequence = w.repeated()
        val caps = w.printer.capabilities
        val pwg = w.plan.format == OutputFormat.PWG_RASTER
        val back = if (pwg) SheetBack.fromIpp(caps.pwgSheetBack) else SheetBack.fromUrf(caps.urf)
        val job = RasterJob(w.settings.paper, w.settings.duplex, w.settings.quality, sequence.size, back, w.settings.mediaType.orEmpty())
        val attributes = IppMapping.jobAttributes(w.settings, caps, w.plan.format, copies = 1, pages = null, originalPdf = false)
        return client.printJob(w.job.title, w.plan.format.mime, attributes) { out ->
            if (pwg) {
                val encoder = PwgRasterEncoder(out, job)
                encoder.start()
                sheets(w, sequence) { encoder.writePage(it) }
            } else {
                val encoder = UrfEncoder(out, job)
                encoder.start()
                sheets(w, sequence) { encoder.writePage(it) }
            }
        }
    }

    private fun sendJpeg(client: IppClient, w: Work, side: SheetSide): Int {
        val look = if (w.plan.color) PreviewLook.Color else PreviewLook.Grey
        val bitmap = SheetRenderer.preview(w.pages, side, (side.size.width / 72f * w.plan.dpi).roundToInt(), look)
        val data = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, data)
        bitmap.recycle()
        val attributes = IppMapping.jobAttributes(w.settings, w.printer.capabilities, OutputFormat.JPEG, 1, null, originalPdf = false, landscape = side.isLandscape)
        return client.printJob(w.job.title, OutputFormat.JPEG.mime, attributes) { data.writeTo(it) }
    }

    /** Asks the printer about the job until it is finished. The app only says Printed when the printer says completed. */
    private suspend fun follow(client: IppClient, id: Int, w: Work, registry: LinkRegistry) {
        val address = w.printer.endpoint.displayAddress
        var misses = 0
        while (true) {
            val status = try {
                sending(registry, address) { client.getJobStatus(id) }.also { misses = 0 }
            } catch (e: PrintException) {
                val gone = (e.cause as? IppStatusException)?.status
                // Small printers forget a job as soon as it is done, and some cannot report at all.
                if (gone == IppStatus.CLIENT_ERROR_NOT_FOUND || gone == IppStatus.SERVER_ERROR_OPERATION || ++misses >= MAX_MISSES) {
                    jobs.move(w.job.id, JobState.SENT)
                    return
                }
                delay(POLL_MS)
                continue
            }
            when (status.state) {
                IppJobStatus.STATE_COMPLETED -> {
                    jobs.move(w.job.id, JobState.PRINTED)
                    return
                }
                IppJobStatus.STATE_CANCELED -> throw PrintException(PrintError.PrinterRejectedJob("The job was cancelled at the printer."))
                IppJobStatus.STATE_ABORTED -> throw PrintException(PrintError.PrinterRejectedJob(status.message.ifBlank { "The printer stopped the job: ${status.reasons.joinToString { IppMapping.readable(it) }}" }))
                IppJobStatus.STATE_STOPPED -> attention(w)
                else -> {
                    val alert = gateway.status(w.printer).alerts.firstOrNull { it.blocking }
                    if (alert == null) jobs.move(w.job.id, JobState.PRINTING) else jobs.move(w.job.id, JobState.NEEDS_ATTENTION, PrintError.PrinterNeedsAttention(alert))
                }
            }
            delay(POLL_MS)
        }
    }

    private suspend fun attention(w: Work) {
        val alert = gateway.status(w.printer).alerts.firstOrNull() ?: app.printnest.core.model.PrinterAlert.OTHER
        jobs.move(w.job.id, JobState.NEEDS_ATTENTION, PrintError.PrinterNeedsAttention(alert))
    }

    private suspend fun cancelOnPrinter(printer: Printer, ids: List<Int>) {
        val client = gateway.client(printer, gateway.links(printer))
        for (id in ids) {
            try {
                withContext(Dispatchers.IO) { client.cancelJob(id) }
            } catch (_: IOException) {
                // The printer may have finished the job already. It is cancelled in the app either way.
            }
        }
    }

    // ---- Direct connections ----

    private suspend fun direct(w: Work) {
        val registry = LinkRegistry()
        val address = w.printer.endpoint.displayAddress
        val links = registry.track(gateway.links(w.printer))
        val lpd = w.printer.endpoint.type == ConnectionType.LPD
        jobs.move(w.job.id, JobState.SENDING)
        sending(registry, address) {
            if (lpd) {
                val spool = File.createTempFile("lpd", ".prn", context.cacheDir)
                try {
                    BufferedOutputStream(spool.outputStream(), BUFFER).use { encode(w, it) }
                    LpdClient(links, w.printer.endpoint.path).print(w.job.title, spool)
                } finally {
                    spool.delete()
                }
            } else {
                send(links, w)
            }
        }
        jobs.move(w.job.id, JobState.SENT)
    }

    private fun send(links: LinkFactory, w: Work) {
        links.open().use { link ->
            val out = BufferedOutputStream(link.output, BUFFER)
            encode(w, out)
            out.flush()
            link.finish()
        }
    }

    private fun encode(w: Work, out: OutputStream) {
        val s = w.settings
        when (w.plan.format) {
            OutputFormat.PCL -> PclEncoder(out, w.job.title, s.paper, s.duplex, w.plan.dpi, s.dither, s.threshold).run {
                start()
                sheets(w, w.repeated()) { writePage(it) }
                finish()
            }
            OutputFormat.POSTSCRIPT -> PostScriptEncoder(out, w.job.title, s.paper, s.duplex, w.repeated().size).run {
                start()
                sheets(w, w.repeated()) { writePage(it) }
                finish()
            }
            OutputFormat.ESC_POS -> receipts(w, out)
            OutputFormat.TSPL, OutputFormat.ZPL -> labels(w, out)
            OutputFormat.PDF -> {
                val file = File.createTempFile("job", ".pdf", context.cacheDir)
                try {
                    compose(w, w.repeated().map { i -> i?.let { w.sides[it] } }, file)
                    file.inputStream().use { it.copyTo(out) }
                } finally {
                    file.delete()
                }
            }
            OutputFormat.PWG_RASTER, OutputFormat.URF, OutputFormat.JPEG -> throw PrintException(PrintError.UnknownLanguage)
        }
    }

    /** Hands every side to [write] as pixels, one after the other. */
    private fun sheets(w: Work, sequence: List<Int?>, write: (PageRaster) -> Unit) {
        val paper = w.settings.paper
        val width = (paper.widthMm / MM_PER_INCH * w.plan.dpi).roundToInt()
        val height = (paper.heightMm / MM_PER_INCH * w.plan.dpi).roundToInt()
        for (index in sequence) {
            if (index == null) {
                write(BlankRaster(width, height, w.plan.dpi, if (w.plan.color) 3 else 1))
            } else {
                val raster = SheetRaster(w.pages, w.sides[index], width, height, w.plan.dpi, w.plan.color)
                write(raster)
                raster.release()
                w.progress.value++
            }
        }
    }

    private fun receipts(w: Work, out: OutputStream) {
        val dots = w.printer.capabilities.headDots.takeIf { it > 0 } ?: HeadWidth.forPaper(w.settings.paper)
        val encoder = EscPosEncoder(out, w.settings.dither, w.settings.threshold, w.printer.capabilities.cutsPaper)
        encoder.start()
        for (index in LayoutEngine.expandCopies(w.sides.size, w.settings.copies, w.settings.collate, Duplex.NONE)) {
            val side = w.sides[index ?: continue]
            val height = (side.size.height * dots / side.size.width).roundToInt().coerceAtLeast(1)
            val raster = SheetRaster(w.pages, side, dots, height, CapabilityResolver.THERMAL_DPI, color = false, turnLandscape = false)
            encoder.writePage(TrimmedRaster.of(raster))
            raster.release()
            w.progress.value++
        }
    }

    private fun labels(w: Work, out: OutputStream) {
        val paper = w.settings.paper
        val head = w.printer.capabilities.headDots.takeIf { it > 0 } ?: MAX_LABEL_DOTS
        val width = min((paper.widthMm * DOTS_PER_MM).roundToInt(), maxOf(head, DEFAULT_LABEL_DOTS))
        val height = (paper.heightMm * DOTS_PER_MM).roundToInt()
        for (side in w.sides) {
            val raster = SheetRaster(w.pages, side, width, height, CapabilityResolver.THERMAL_DPI, color = false)
            if (w.printer.capabilities.language == PageLanguage.ZPL) {
                ZplEncoder(out, w.settings.dither, w.settings.threshold).writePage(raster, w.settings.copies)
            } else {
                TsplEncoder(out, w.settings.dither, w.settings.threshold).writePage(raster, paper, w.settings.copies)
            }
            raster.release()
            w.progress.value += w.settings.copies
        }
    }

    private companion object {
        const val BUFFER = 32 * 1024
        const val JPEG_QUALITY = 92
        const val POLL_MS = 2_000L
        const val MAX_MISSES = 8
        const val SAME_PT = 6f
        const val MM_PER_INCH = 25.4f
        const val DOTS_PER_MM = 8f
        const val DEFAULT_LABEL_DOTS = 832
        const val MAX_LABEL_DOTS = 832
    }
}

/** Leaves out the white end of a page, so a short note does not feed a metre of receipt paper. */
class TrimmedRaster private constructor(private val source: PageRaster, override val height: Int) : PageRaster by source {
    companion object {
        private const val MARGIN_ROWS = 16
        private const val WHITE = 250

        fun of(source: PageRaster): PageRaster {
            val rows = min(source.bandRows, source.height)
            val buffer = ByteArray(source.rowBytes * rows)
            var end = source.height
            while (end > 0) {
                val start = maxOf(0, end - rows)
                source.read(start, end - start, buffer)
                val last = (0 until (end - start) * source.rowBytes).lastOrNull { buffer[it].toInt() and 0xFF < WHITE }
                if (last != null) return TrimmedRaster(source, min(source.height, start + last / source.rowBytes + 1 + MARGIN_ROWS))
                end = start
            }
            return TrimmedRaster(source, min(source.height, MARGIN_ROWS))
        }
    }
}
