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
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.cover.PolicyStep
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

/** A cover that comes after the papers, with the document that it belongs to. */
data class RunCover(val document: String, val cover: Cover)

/**
 * Papers that belong together, for example a policy once in colour, twice in black and white, and then its cover. The
 * [covers] are printed last, each one after somebody has put it into the printer. [document] leads back to the first document.
 * [out] are jobs that did not work and that the user wants to leave out.
 */
data class PrintRun(val title: String, val document: String, val printerId: String, val jobs: List<Long>, val covers: List<RunCover> = emptyList(), val coverJobs: List<Long> = emptyList(), val out: Set<Long> = emptySet())

/** A run together with what its [jobs] are doing. A job that was deleted from the queue is not among them any more, and nobody waits for it. */
data class RunState(val run: PrintRun, val jobs: List<PrintJob>) {
    private val papers: List<PrintJob> get() = jobs.filter { it.id in run.jobs && it.id !in run.out }
    private val waiting: Boolean get() = jobs.any { !it.state.finished } || failed != null
    val failed: PrintJob? get() = jobs.firstOrNull { it.state == JobState.FAILED && it.id !in run.out }
    val going: PrintJob? get() = jobs.firstOrNull { !it.state.finished }

    /** No paper has come out, because the user has stopped or left out all of them. The cover is not asked for then. */
    val stopped: Boolean get() = !waiting && (papers.isNotEmpty() && papers.all { it.state == JobState.CANCELLED } || run.out.containsAll(run.jobs))

    /** Something is missing on paper, because the user has stopped it or left it out. */
    val partly: Boolean get() = run.out.isNotEmpty() || jobs.any { it.state == JobState.CANCELLED }

    /** The cover whose turn it is, as soon as everything before it is out. */
    val nextCover: RunCover? get() = if (waiting || stopped) null else run.covers.getOrNull(run.coverJobs.size)
    val finished: Boolean get() = !waiting && (stopped || run.coverJobs.size >= run.covers.size)
}

/** Prints several papers one after the other and remembers the covers that come last, also when the screen is left meanwhile. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PrintRuns @Inject constructor(private val manager: PrintJobManager, private val jobs: JobRepository, private val printers: PrinterRepository, private val covers: CoverStore, private val documents: DocumentStore, private val policies: PolicyDesk) {
    private val _run = MutableStateFlow<PrintRun?>(null)
    val run: StateFlow<PrintRun?> = _run.asStateFlow()

    val state: Flow<RunState?> = _run.flatMapLatest { run -> if (run == null) flowOf(null) else combine((run.jobs + run.coverJobs).map { jobs.watch(it) }) { all -> RunState(run, all.filterNotNull()) } }

    /** Sends every part to the printer. The queue keeps their order. */
    suspend fun start(title: String, printer: Printer, parts: List<RunPart>, covers: List<RunCover>) {
        val ids = ArrayList<Long>()
        try {
            parts.forEach { p -> ids += manager.submit(p.document.title, printer, documents.pdf(p.document.id), p.document.pageCount, p.settings, p.remember) }
        } finally {
            // When one of them cannot be handed over, the user prints everything once more. Then the first ones must not come out twice.
            if (ids.size < parts.size) ids.forEach { manager.cancel(it) }
        }
        _run.value = PrintRun(title, parts.first().document.id, printer.id, ids, covers)
        // Kept already now, so that a cover is not lost when the phone closes the app before it is printed.
        covers.forEach { this.covers.keep(it.cover, it.document) }
    }

    /** Prints a cover. When a run is waiting for the cover of the same document, this is the one. */
    suspend fun printCover(cover: Cover, printer: Printer, document: String = "") {
        val settings = coverSettings(printer)
        val page = covers.document(listOf(cover))
        val job = manager.submit(page.title, printer, documents.pdf(page.id), page.pageCount, settings, printer.lastSettings ?: settings)
        _run.value?.let { run -> if (document.isNotEmpty() && run.covers.getOrNull(run.coverJobs.size)?.document == document) _run.value = run.copy(coverJobs = run.coverJobs + job) }
        covers.keep(cover, document)
        if (document.isNotEmpty()) policies.tell(PolicyStep.COVERED, document)
    }

    /** Prints the cover of the run whose turn it is. */
    suspend fun printNextCover() {
        val run = _run.value ?: return
        val next = run.covers.getOrNull(run.coverJobs.size) ?: return
        val printer = printers.byId(run.printerId) ?: throw PrintException(PrintError.PrinterRemoved)
        // It may have been corrected in the studio while the papers came out.
        printCover(covers.drafts.value[next.document] ?: next.cover, printer, next.document)
    }

    /** Goes on without a job that did not work. */
    fun leaveOut(id: Long) {
        _run.value = _run.value?.let { it.copy(out = it.out + id) }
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
