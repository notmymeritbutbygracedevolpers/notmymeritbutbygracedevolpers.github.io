package app.printnest.print.service

import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.ColorMode
import app.printnest.core.model.Duplex
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.SizePt
import app.printnest.core.policy.Cover
import app.printnest.render.DocumentStore
import app.printnest.render.PdfPages
import app.printnest.render.PreparedDocument
import app.printnest.render.cover.CoverStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A document and how it is to be printed. */
class RunPart(val document: PreparedDocument, val settings: PrintSettings)

/**
 * Papers that belong together, for example a policy once in colour, twice in black and white, and then its cover. [cover]
 * is printed last and only after somebody has put it into the printer. [document] leads back to the first document.
 */
data class PrintRun(val title: String, val document: String, val printerId: String, val jobs: List<Long>, val cover: Cover? = null, val coverJob: Long = 0)

/** A run together with what its jobs are doing. */
data class RunState(val run: PrintRun, val jobs: List<PrintJob>, val coverJob: PrintJob?) {
    val papersDone: Boolean get() = jobs.isNotEmpty() && jobs.all { it.state.finished }
    val failed: PrintJob? get() = (jobs + listOfNotNull(coverJob)).firstOrNull { it.state == JobState.FAILED }

    /** The papers are out and the cover has not been printed yet. */
    val waitsForCover: Boolean get() = run.cover != null && run.coverJob == 0L && papersDone && failed == null
    val finished: Boolean get() = papersDone && (run.cover == null || coverJob?.state?.finished == true)
}

/** Prints several papers one after the other and remembers the cover that comes last, also when the screen is left meanwhile. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PrintRuns @Inject constructor(private val manager: PrintJobManager, private val jobs: JobRepository, private val printers: PrinterRepository, private val covers: CoverStore, private val documents: DocumentStore) {
    private val _run = MutableStateFlow<PrintRun?>(null)
    val run: StateFlow<PrintRun?> = _run.asStateFlow()

    val state: Flow<RunState?> = _run.flatMapLatest { run ->
        if (run == null) flowOf(null) else {
            val watched = combine(run.jobs.map { jobs.watch(it) }) { all -> all.filterNotNull() }
            combine(watched, if (run.coverJob == 0L) flowOf(null) else jobs.watch(run.coverJob)) { list, cover -> RunState(run, list, cover) }
        }
    }

    /** Sends every part to the printer. The queue keeps their order. */
    suspend fun start(title: String, printer: Printer, parts: List<RunPart>, cover: Cover?) {
        val ids = parts.map { p -> manager.submit(p.document.title, printer, documents.pdf(p.document.id), p.document.pageCount, p.settings) }
        _run.value = PrintRun(title, parts.first().document.id, printer.id, ids, cover)
    }

    /** Prints a cover on its own, or the one of the run that is going on. */
    suspend fun printCover(cover: Cover, printer: Printer, settings: PrintSettings = coverSettings(printer)): Long {
        val document = covers.document(listOf(cover))
        val id = manager.submit(document.title, printer, documents.pdf(document.id), document.pageCount, settings, printer.lastSettings ?: settings.copy(color = ColorMode.COLOR))
        covers.keep(cover)
        return id
    }

    suspend fun printWaitingCover() {
        val run = _run.value ?: return
        val cover = run.cover ?: return
        val printer = printers.byId(run.printerId) ?: return
        _run.value = run.copy(coverJob = printCover(cover, printer))
    }

    fun changeCover(cover: Cover?) {
        _run.value = _run.value?.copy(cover = cover)
    }

    fun forget() {
        _run.value = null
    }

    companion object {
        /** The cover keeps its exact size, because everything on it has its place on the printed envelope. */
        fun coverSettings(printer: Printer): PrintSettings =
            (printer.lastSettings ?: PrintSettings()).asMade(SizePt(595.28f, 841.89f), printer.capabilities.papers).copy(copies = 1, color = ColorMode.COLOR, duplex = Duplex.NONE, pageRange = "")

        /** Pages that were made for one paper size keep that size. */
        suspend fun sizeOf(documents: DocumentStore, id: String) = withContext(Dispatchers.IO) { PdfPages.open(documents.pdf(id)).use { it.sizes.firstOrNull() } }
    }
}
