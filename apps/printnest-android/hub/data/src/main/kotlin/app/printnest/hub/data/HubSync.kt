package app.printnest.hub.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import android.util.Log
import app.printnest.core.data.Vault
import app.printnest.core.data.Wire
import app.printnest.core.hub.Answer
import app.printnest.core.hub.Client
import app.printnest.core.hub.Paper
import app.printnest.core.hub.Reason
import app.printnest.core.hub.Sync
import app.printnest.print.service.news.OnWake
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** What came of talking to the sheet: [sent] and [got] count the records, [reason] says why it did not work. */
data class SyncResult(val sent: Int = 0, val got: Int = 0, val files: Int = 0, val reason: Reason? = null, val offline: Boolean = false, val detail: String = "") {
    val worked: Boolean get() = reason == null && !offline
}

/** Keeps this phone and the user's own Google Sheet the same, in both directions. Nothing is sent anywhere before the user has linked one. */
@Singleton
class HubSync @Inject constructor(@ApplicationContext private val context: Context, private val store: HubStore, private val files: HubFiles, private val prefs: HubPrefs, private val vault: Vault) : OnWake {
    private val door = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val following = AtomicBoolean()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val online: Boolean
        get() = context.getSystemService(ConnectivityManager::class.java).let { it.getNetworkCapabilities(it.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true }

    override suspend fun wake() {
        follow()
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (prefs.now().sheet.isEmpty()) return scheduler.cancel(ID)
        if (scheduler.getPendingJob(ID) == null) scheduler.schedule(JobInfo.Builder(ID, ComponentName(context, SyncClock::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(EVERY_MS).build())
        scope.launch { run() }
    }

    /** A change on the phone is in the sheet a few seconds later. */
    @OptIn(FlowPreview::class)
    private fun follow() {
        if (following.compareAndSet(false, true)) scope.launch { store.touched.debounce(CALM_MS).collect { run() } }
    }

    /** The key that opens the sheet. The phone makes it once, and it stands in the script that the user pastes. */
    suspend fun key(): String = vault.get(KEY) ?: ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }.also { vault.put(KEY, it) }

    /** Somebody who links a second phone types the key of the first one. */
    suspend fun setKey(value: String) = vault.put(KEY, value.trim())

    /** The text for Apps Script, with the page for the computer inside. */
    suspend fun script(): String {
        val page = context.assets.open(PAGE).use { it.readBytes() }
        val packed = java.io.ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(page) } }.toByteArray()
        return Sync.script(key(), Base64.encodeToString(packed, Base64.NO_WRAP))
    }

    /** Tries the address once, and links the phone with the sheet when it answers. */
    suspend fun link(address: String): SyncResult = door.withLock {
        if (!Sync.isAddress(address)) return SyncResult(reason = Reason.NOT_A_SHEET)
        val answer = try {
            Sync.answer(Wire.post(address.trim(), Sync.hello(key())))
        } catch (e: IOException) {
            return SyncResult(offline = true, detail = e.message.orEmpty())
        }
        when (answer) {
            is Answer.Hello -> {
                prefs.change { it.copy(sheet = address.trim(), sheetName = answer.name, sheetPage = answer.address, stamp = 0, syncedAt = 0, syncTrouble = "") }
                store.sendAll()
                SyncResult()
            }
            is Answer.No -> SyncResult(reason = answer.reason, detail = answer.detail)
            else -> SyncResult(reason = Reason.OTHER)
        }
    }

    suspend fun unlink() {
        prefs.change { it.copy(sheet = "", sheetName = "", sheetPage = "", stamp = 0, syncedAt = 0, syncTrouble = "") }
        wake()
    }

    /** Sends what waits here and fetches what is new over there, then the files. */
    suspend fun run(): SyncResult = door.withLock {
        val address = prefs.now().sheet
        if (address.isEmpty()) return SyncResult(offline = true)
        if (!online) return SyncResult(offline = true)
        _busy.value = true
        try {
            val result = records(address)
            val all = if (result.worked && prefs.now().drive) result.copy(files = upload(address)) else result
            prefs.change { it.copy(syncTrouble = result.reason?.name.orEmpty(), syncedAt = if (result.worked) System.currentTimeMillis() else it.syncedAt) }
            all
        } catch (e: IOException) {
            // The internet went away in the middle. What was not confirmed is still waiting, and is sent again.
            SyncResult(offline = true, detail = e.message.orEmpty())
        } finally {
            _busy.value = false
        }
    }

    private suspend fun records(address: String): SyncResult {
        var sent = 0
        var got = 0
        do {
            val waiting = store.waiting(AT_ONCE)
            val stamp = prefs.now().stamp
            when (val answer = Sync.answer(Wire.post(address, Sync.request(key(), stamp, waiting)))) {
                is Answer.Rows -> {
                    store.sent(waiting)
                    got += store.take(answer.records)
                    sent += waiting.size
                    prefs.change { it.copy(stamp = answer.stamp) }
                }
                is Answer.No -> return SyncResult(sent, got, reason = answer.reason, detail = answer.detail)
                else -> return SyncResult(sent, got, reason = Reason.OTHER)
            }
        } while (waiting.size == AT_ONCE)
        return SyncResult(sent, got)
    }

    /** Puts papers into the user's Google Drive that are not there yet. A few at a time, because each of them is a request of its own. */
    private suspend fun upload(address: String): Int {
        val state = store.open()
        var done = 0
        for (paper in state.papers.filter { it.drive.isEmpty() && files.has(it.file) }.take(FILES_AT_ONCE)) {
            val file = files.file(paper.file) ?: continue
            if (file.length() > MOST_BYTES) continue
            val name = listOf(state.client(paper.client)?.name.orEmpty(), paper.kind.label, paper.title).filter { it.isNotBlank() }.joinToString(" - ") + "." + file.extension
            val answer = Sync.answer(Wire.post(address, Sync.put(key(), folder(state.client(paper.client)), name, mime(file.extension), Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))))
            if (answer !is Answer.Stored) return done
            store.save(paper.copy(drive = answer.id))
            done++
        }
        return done
    }

    private fun folder(client: Client?): String = listOfNotNull(client?.name?.ifBlank { null }, client?.house?.ifBlank { null }).joinToString(", ")

    /** Fetches a paper that another phone or the computer has put into Drive. True when it is here now. */
    suspend fun fetch(paper: Paper): Boolean {
        if (files.has(paper.file)) return true
        val address = prefs.now().sheet
        if (address.isEmpty() || paper.drive.isEmpty()) return false
        val answer = Sync.answer(Wire.post(address, Sync.get(key(), paper.drive)))
        if (answer !is Answer.File) return false
        val bytes = try {
            Base64.decode(answer.data, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (files.file(paper.file) != null) files.write(paper.file, bytes) else {
            // The computer has no name of its own for the file.
            val name = newId() + "." + ending(answer.mime)
            files.write(name, bytes)
            store.save(paper.copy(file = name))
        }
        return true
    }

    /** A paper that was deleted on the phone goes into the bin of Drive, where it can still be found for a month. */
    suspend fun bin(paper: Paper) {
        val address = prefs.now().sheet
        if (address.isEmpty() || paper.drive.isEmpty() || !online) return
        try {
            val answer = Sync.answer(Wire.post(address, Sync.bin(key(), paper.drive)))
            if (answer is Answer.No) Log.i("PrintNest", "The file stays in Drive: ${answer.reason}")
        } catch (e: IOException) {
            Log.i("PrintNest", "The file stays in Drive", e)
        }
    }

    private fun mime(ending: String): String = when (ending) { "pdf" -> "application/pdf"; "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
    private fun ending(mime: String): String = when (mime) { "application/pdf" -> "pdf"; "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }

    companion object {
        /** The page for the computer. It is sent along inside the script. */
        const val PAGE = "desk.html"
        private const val KEY = "sheet.key"
        private const val ID = 7301
        private const val EVERY_MS = 60 * 60 * 1000L
        private const val CALM_MS = 4_000L
        private const val AT_ONCE = 200
        private const val FILES_AT_ONCE = 6
        private const val MOST_BYTES = 24L * 1024 * 1024
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncDoor {
    fun sync(): HubSync
}

/** Android calls this about once an hour, when there is an internet connection. */
class SyncClock : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val sync = EntryPointAccessors.fromApplication(this, SyncDoor::class.java).sync()
        work = scope.launch {
            val result = sync.run()
            jobFinished(params, result.offline)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}
