package app.printnest.print.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.printnest.core.data.JobRepository
import app.printnest.core.data.PrinterRepository
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.render.DocumentStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** The print queue. Jobs for one printer run one after the other. Different printers work at the same time. */
@Singleton
class PrintJobManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: PrintEngine,
    private val jobs: JobRepository,
    private val printers: PrinterRepository,
    private val documents: DocumentStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = ConcurrentHashMap<Long, Job>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** Called once when the app starts. Jobs that were cut off are marked, waiting ones continue. */
    fun recover() = scope.launch {
        for (job in jobs.unfinished()) {
            if (running.containsKey(job.id)) continue
            if (job.state == JobState.QUEUED) start(job.id, job.printerId) else jobs.move(job.id, JobState.FAILED, PrintError.Interrupted)
        }
        documents.clean(neededDocuments())
    }

    /** Folders that unfinished jobs still read from. */
    suspend fun neededDocuments(): Set<String> = jobs.unfinished().mapNotNull { File(it.documentPath).parentFile?.name }.toSet()

    /** How far each running job is, from 0 to 1. */
    val progress: StateFlow<Map<Long, Float>> get() = engine.progress

    /** [remember] holds the settings that the next document starts with. They differ from [settings] for pages with a page setup of their own. */
    suspend fun submit(title: String, printer: Printer, document: File, pageCount: Int, settings: PrintSettings, remember: PrintSettings = settings): Long {
        val id = jobs.enqueue(title, printer, document.path, pageCount, settings)
        printers.rememberSettings(printer.id, remember)
        start(id, printer.id)
        return id
    }

    private fun start(id: Long, printerId: String) {
        keepAlive()
        running[id] = scope.launch {
            try {
                locks.getOrPut(printerId) { Mutex() }.withLock {
                    jobs.byId(id)?.takeIf { it.state == JobState.QUEUED }?.let { engine.run(it) }
                }
            } finally {
                running.remove(id)
            }
        }
    }

    fun cancel(id: Long) = scope.launch {
        running[id]?.cancel()
        // A job still waiting for its turn never reached the engine, so it is closed here.
        jobs.move(id, JobState.CANCELLED)
    }

    /** Retry and Reprint: the same document and settings go to the end of the queue. */
    fun again(id: Long) = scope.launch {
        val job = jobs.byId(id) ?: return@launch
        if (!job.state.finished) return@launch
        if (jobs.move(id, JobState.QUEUED)) start(id, job.printerId)
    }

    private fun keepAlive() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, PrintJobService::class.java))
        } catch (_: IllegalStateException) {
            // Android refuses this when the job comes from the system print service while the app is in
            // the background. The system keeps the process running for that job, so it still finishes.
        }
    }
}
