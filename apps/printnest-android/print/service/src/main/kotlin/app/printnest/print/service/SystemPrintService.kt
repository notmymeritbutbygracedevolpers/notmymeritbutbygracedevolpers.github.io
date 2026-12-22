package app.printnest.print.service

import android.print.PrintAttributes
import android.print.PrintAttributes.MediaSize
import android.print.PrintAttributes.Resolution
import android.print.PrintJobId
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.ColorMode
import app.printnest.core.model.Duplex
import app.printnest.core.model.JobState
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterState
import app.printnest.core.model.Scaling
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt

/** Makes saved printers available in the Print dialog of every app. */
@AndroidEntryPoint
class SystemPrintService : PrintService() {
    @Inject lateinit var repository: PrinterRepository

    @Inject lateinit var jobs: JobRepository

    @Inject lateinit var manager: PrintJobManager

    @Inject lateinit var gateway: PrinterGateway

    @Inject lateinit var documents: DocumentStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ours = HashMap<PrintJobId, Long>()

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession = Session()

    private inner class Session : PrinterDiscoverySession() {
        private var listing: Job? = null
        private val tracking = HashMap<PrinterId, Job>()

        override fun onStartPrinterDiscovery(priorityList: MutableList<PrinterId>) {
            listing?.cancel()
            listing = scope.launch {
                repository.printers.collect { list ->
                    val shown = list.map { info(it, PrinterInfo.STATUS_IDLE) }
                    val gone = getPrinters().map { it.id }.filter { id -> shown.none { it.id == id } }
                    if (gone.isNotEmpty()) removePrinters(gone)
                    addPrinters(shown)
                }
            }
        }

        override fun onStopPrinterDiscovery() {
            listing?.cancel()
        }

        override fun onValidatePrinters(printerIds: MutableList<PrinterId>) = Unit

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            tracking[printerId]?.cancel()
            tracking[printerId] = scope.launch {
                val saved = repository.byId(printerId.localId) ?: return@launch
                addPrinters(listOf(info(saved, PrinterInfo.STATUS_IDLE)))
                val state = gateway.status(saved).state
                val fresh = try {
                    gateway.refresh(saved)
                } catch (_: PrintException) {
                    // The printer does not answer now. Its saved details are shown with the state below.
                    saved
                }
                val shown = when (state) {
                    PrinterState.OFFLINE, PrinterState.STOPPED -> PrinterInfo.STATUS_UNAVAILABLE
                    PrinterState.BUSY -> PrinterInfo.STATUS_BUSY
                    else -> PrinterInfo.STATUS_IDLE
                }
                addPrinters(listOf(info(fresh, shown)))
            }
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) {
            tracking.remove(printerId)?.cancel()
        }

        override fun onDestroy() {
            listing?.cancel()
            tracking.values.forEach { it.cancel() }
        }

        private fun info(printer: Printer, status: Int): PrinterInfo {
            val id = generatePrinterId(printer.id)
            return PrinterInfo.Builder(id, printer.displayName, status).setDescription(printer.capabilities.makeAndModel.ifBlank { printer.endpoint.type.label })
                .setCapabilities(SystemPrintMapping.capabilities(id, printer)).build()
        }
    }

    override fun onPrintJobQueued(printJob: android.printservice.PrintJob) {
        val attributes = printJob.info.attributes
        val copies = printJob.info.copies
        val title = printJob.document.info.name.ifBlank { printJob.info.label }
        val target = printJob.info.printerId?.localId
        val data = printJob.document.data
        if (data == null || target == null) {
            printJob.fail(getString(R.string.error_no_document))
            return
        }
        printJob.start()
        scope.launch {
            val printer = repository.byId(target)
            if (printer == null) {
                data.close()
                printJob.fail(getString(R.string.error_printer_removed))
                return@launch
            }
            try {
                val document = documents.create(title, DocumentKind.PDF) { file ->
                    withContext(Dispatchers.IO) { android.os.ParcelFileDescriptor.AutoCloseInputStream(data).use { input -> file.outputStream().use { input.copyTo(it) } } }
                }
                val settings = SystemPrintMapping.settings(attributes, copies, printer)
                val id = manager.submit(document.title, printer, documents.pdf(document.id), document.pageCount, settings)
                ours[printJob.id] = id
                follow(printJob, id)
            } catch (e: PrintException) {
                printJob.fail(e.error.message)
            } catch (_: IOException) {
                printJob.fail(getString(R.string.error_no_document))
            }
        }
    }

    private suspend fun follow(printJob: android.printservice.PrintJob, id: Long) {
        jobs.watch(id).onEach { job ->
            when (job?.state) {
                null -> printJob.cancel()
                JobState.NEEDS_ATTENTION -> printJob.block(job.errorTitle)
                JobState.PRINTING, JobState.SENDING -> if (printJob.isBlocked) printJob.start()
                JobState.SENT, JobState.PRINTED -> printJob.complete()
                JobState.FAILED -> printJob.fail(job.errorTitle)
                JobState.CANCELLED -> printJob.cancel()
                else -> Unit
            }
        }.first { it == null || it.state.finished }
        ours.remove(printJob.id)
    }

    override fun onRequestCancelPrintJob(printJob: android.printservice.PrintJob) {
        val id = ours[printJob.id]
        if (id == null) printJob.cancel() else manager.cancel(id)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

/** Translates between Android's print types and the app's own. */
object SystemPrintMapping {
    private val KNOWN = mapOf(
        "a4" to MediaSize.ISO_A4, "a3" to MediaSize.ISO_A3, "a5" to MediaSize.ISO_A5, "a6" to MediaSize.ISO_A6, "b5" to MediaSize.ISO_B5, "b5jis" to MediaSize.JIS_B5,
        "letter" to MediaSize.NA_LETTER, "legal" to MediaSize.NA_LEGAL, "4x6" to MediaSize.NA_INDEX_4X6,
    )

    fun mediaSize(paper: PaperSize): MediaSize {
        KNOWN[paper.id]?.let { return it }
        // Receipt paper has no fixed length. A long page is offered, and the empty end is not printed.
        val height = if (paper.isRoll) ROLL_LENGTH_MM else paper.heightMm
        return MediaSize("printnest_${paper.id}", paper.label, mils(paper.widthMm), mils(height))
    }

    fun paper(size: MediaSize, offered: List<PaperSize>): PaperSize {
        val upright = size.asPortrait()
        val w = upright.widthMils * MM_PER_MIL
        val h = upright.heightMils * MM_PER_MIL
        offered.firstOrNull { it.isRoll && "printnest_${it.id}" == size.id }?.let { return it }
        val asked = PaperSize(size.id, size.id, w, h, "custom_system_${w.roundToInt()}x${h.roundToInt()}mm")
        return (offered + Papers.sheets).firstOrNull { it.sameSizeAs(asked) } ?: Papers.custom(w, h)
    }

    fun capabilities(id: PrinterId, printer: Printer): PrinterCapabilitiesInfo {
        val caps = printer.capabilities
        val papers = caps.papers.ifEmpty { listOf(Papers.A4, Papers.LETTER) }.take(MAX_PAPERS)
        val preferred = printer.lastSettings?.paper?.let { last -> papers.firstOrNull { it.sameSizeAs(last) } } ?: papers.first()
        val dpi = caps.resolutionsDpi.filter { it in 100..1200 }.ifEmpty { listOf(300) }
        val builder = PrinterCapabilitiesInfo.Builder(id).setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        papers.map { it to mediaSize(it) }.distinctBy { it.second.id }.forEach { (paper, size) -> builder.addMediaSize(size, paper == preferred) }
        val best = dpi.minBy { kotlin.math.abs(it - 300) }
        dpi.distinct().forEach { builder.addResolution(Resolution("r$it", "$it dpi", it, it), it == best) }
        val mono = PrintAttributes.COLOR_MODE_MONOCHROME
        if (caps.color) builder.setColorModes(mono or PrintAttributes.COLOR_MODE_COLOR, PrintAttributes.COLOR_MODE_COLOR) else builder.setColorModes(mono, mono)
        val one = PrintAttributes.DUPLEX_MODE_NONE
        if (caps.duplex) {
            builder.setDuplexModes(one or PrintAttributes.DUPLEX_MODE_LONG_EDGE or PrintAttributes.DUPLEX_MODE_SHORT_EDGE, one)
        } else {
            builder.setDuplexModes(one, one)
        }
        return builder.build()
    }

    /** The other app has already laid the pages out for this paper, so they are printed without shrinking again. */
    fun settings(a: PrintAttributes, copies: Int, printer: Printer): PrintSettings {
        val base = printer.lastSettings ?: PrintSettings()
        return base.copy(
            paper = a.mediaSize?.let { paper(it, printer.capabilities.papers) } ?: base.paper, copies = copies.coerceIn(1, PrintSettings.MAX_COPIES), pageRange = "",
            color = if (a.colorMode == PrintAttributes.COLOR_MODE_MONOCHROME) ColorMode.MONO else ColorMode.COLOR,
            duplex = when (a.duplexMode) { PrintAttributes.DUPLEX_MODE_LONG_EDGE -> Duplex.LONG_EDGE; PrintAttributes.DUPLEX_MODE_SHORT_EDGE -> Duplex.SHORT_EDGE; else -> Duplex.NONE },
            scaling = Scaling.FIT, margins = app.printnest.core.model.Margins.NONE, pagesPerSheet = 1, posterGrid = 1, booklet = false, reverseOrder = false,
            pageFilter = app.printnest.core.model.PageFilter.ALL, orientation = app.printnest.core.model.Orientation.AUTO, pageBorders = false,
        )
    }

    private fun mils(mm: Float): Int = (mm / MM_PER_MIL).roundToInt()
    private const val MM_PER_MIL = 0.0254f
    private const val ROLL_LENGTH_MM = 297f
    private const val MAX_PAPERS = 30
}
