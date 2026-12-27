package app.printnest.print.service

import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.ColorMode
import app.printnest.core.model.Duplex
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.SizePt
import app.printnest.core.policy.Cover
import app.printnest.render.DocumentStore
import app.printnest.render.PreparedDocument
import app.printnest.render.cover.CoverStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/** A document and how it is to be printed. [remember] holds the settings that the next document starts with. */
class RunPart(val document: PreparedDocument, val settings: PrintSettings, val remember: PrintSettings = settings)

/**
 * Papers that belong together, for example a policy once in colour, twice in black and white, and then its cover. The
 * [covers] are printed last, each one after somebody has put it into the printer. [document] leads back to the first document.
 */
data class PrintRun(val title: String, val document: String, val printerId: String, val jobs: List<Long>, val covers: List<Cover> = emptyList(), val coverJobs: List<Long> = emptyList())

/** A run together with what its jobs are doing. */
data class RunState(val run: PrintRun, val jobs: List<PrintJob>) {
    private val papers: List<PrintJob> get() = jobs.filter { it.id in run.jobs }
    val papersDone: Boolean get() = papers.isNotEmpty() && papers.all { it.state.finished }
    val failed: PrintJob? get() = jobs.firstOrNull { it.state == JobState.FAILED }
    val going: PrintJob? get() = jobs.firstOrNull { !it.state.finished }

    /** The cover whose turn it is, as soon as everything before it is out. */
    val nextCover: Cover? get() = if (failed == null && papersDone && going == null) run.covers.getOrNull(run.coverJobs.size) else null
    val finished: Boolean get() = papersDone && going == null && failed == null && run.coverJobs.size >= run.covers.size
}

/** Prints several papers one after the other and remembers the covers that come last, also when the screen is left meanwhile. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PrintRuns @Inject constructor(private val manager: PrintJobManager, private val jobs: JobRepository, private val printers: PrinterRepository, private val covers: CoverStore, private val documents: DocumentStore) {
    private val _run = MutableStateFlow<PrintRun?>(null)
    val run: StateFlow<PrintRun?> = _run.asStateFlow()

    val state: Flow<RunState?> = _run.flatMapLatest { run -> if (run == null) flowOf(null) else combine((run.jobs + run.coverJobs).map { jobs.watch(it) }) { all -> RunState(run, all.filterNotNull()) } }

    /** Sends every part to the printer. The queue keeps their order. */
    suspend fun start(title: String, printer: Printer, parts: List<RunPart>, covers: List<Cover>) {
        val ids = parts.map { p -> manager.submit(p.document.title, printer, documents.pdf(p.document.id), p.document.pageCount, p.settings, p.remember) }
        _run.value = PrintRun(title, parts.first().document.id, printer.id, ids, covers)
        // Kept already now, so that a cover is not lost when the phone closes the app before it is printed.
        covers.forEach { this.covers.keep(it, parts.first().document.id) }
    }

    /** Prints a cover on its own. */
    suspend fun printCover(cover: Cover, printer: Printer, settings: PrintSettings = coverSettings(printer)): Long {
        val document = covers.document(listOf(cover))
        val id = manager.submit(document.title, printer, documents.pdf(document.id), document.pageCount, settings, printer.lastSettings ?: settings)
        covers.keep(cover)
        return id
    }

    /** Prints the cover of the run whose turn it is. */
    suspend fun printNextCover() {
        val run = _run.value ?: return
        val cover = run.covers.getOrNull(run.coverJobs.size) ?: return
        val printer = printers.byId(run.printerId) ?: throw PrintException(PrintError.PrinterRemoved)
        val job = printCover(cover, printer)
        _run.value = run.copy(coverJobs = run.coverJobs + job)
    }

    /** Leaves out the covers that have not been printed. */
    fun skipCovers() {
        _run.value = _run.value?.let { it.copy(covers = it.covers.take(it.coverJobs.size)) }
    }

    fun forget() {
        _run.value = null
    }

    companion object {
        /** The cover keeps its exact size, because everything on it has its place on the printed envelope. */
        fun coverSettings(printer: Printer): PrintSettings =
            (printer.lastSettings ?: PrintSettings()).asMade(SizePt(595.28f, 841.89f), printer.capabilities.papers).copy(copies = 1, color = ColorMode.COLOR, duplex = Duplex.NONE, pageRange = "")
    }
}
