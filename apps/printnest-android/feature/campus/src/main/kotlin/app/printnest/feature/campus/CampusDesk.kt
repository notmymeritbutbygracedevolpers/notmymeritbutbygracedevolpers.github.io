package app.printnest.feature.campus

import android.content.Context
import android.net.Uri
import android.util.Base64
import app.printnest.core.data.SettingsRepository
import app.printnest.core.data.Vault
import app.printnest.core.data.Wire
import app.printnest.core.hub.Campus
import app.printnest.core.hub.CampusFile
import app.printnest.core.hub.CampusJob
import app.printnest.core.hub.CampusTrouble
import app.printnest.core.hub.Hosts
import app.printnest.core.model.ColorMode
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileName
import app.printnest.print.service.PrintWish
import app.printnest.print.service.PrintWishes
import app.printnest.render.DocumentImporter
import app.printnest.render.ImportResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The print desk of Campus Print: the orders of the students with their files. The phone talks to it the way its own page does. */
@Singleton
class CampusDesk @Inject constructor(
    @ApplicationContext private val context: Context, private val vault: Vault, private val prefs: SettingsRepository, private val importer: DocumentImporter, private val wishes: PrintWishes,
) {
    private val door = Mutex()
    private var known: List<CampusJob> = emptyList()
    private var revision = ""

    /** True once the user has signed in to a desk on this phone. */
    suspend fun signedIn(): Boolean = vault.get(PIN) != null && prefs.campus.first().server.isNotEmpty()

    /** Finds the server that belongs to the page of the desk, and signs in there. */
    suspend fun connect(page: String, pin: String) {
        val address = page.trim().let { if ("://" in it) it else "https://$it" }
        if (Hosts.of(address).isEmpty()) throw CampusTrouble("This is no web address.", 0)
        val server = Campus.server(Wire.get(address)) ?: throw CampusTrouble("There is no print desk on this page.", 0)
        val session = Campus.session(Wire.post(server, Campus.request("/api/login", mapOf("pin" to pin.trim()), who(), "")))
        vault.put(PIN, pin.trim())
        vault.put(SESSION, session)
        prefs.setCampus(prefs.campus.first().copy(page = address, server = server, seen = 0))
        door.withLock { known = emptyList(); revision = "" }
    }

    suspend fun leave() {
        vault.forget("campus.")
        prefs.setCampus(prefs.campus.first().copy(server = "", watch = false))
        door.withLock { known = emptyList(); revision = "" }
    }

    /** All orders. The desk only sends them when something has changed since the last time. */
    suspend fun jobs(): List<CampusJob> = door.withLock {
        Campus.jobs(ask("/api/desk/jobs", mapOf("rev" to revision)))?.let { (rev, all) -> revision = rev; known = all }
        known
    }

    suspend fun mark(job: CampusJob, status: String) = change(job, "status", status)

    suspend fun paid(job: CampusJob, method: String) = change(job, "paid", true, mapOf("method" to method))

    private suspend fun change(job: CampusJob, action: String, value: Any, more: Map<String, Any> = emptyMap()) = door.withLock {
        Campus.check(ask("/api/desk/job", mapOf("id" to job.id, "action" to action, "value" to value) + more))
        revision = ""
    }

    /** Fetches the files of an order, and gives the numbers that they have in the app. How they are to be printed goes with them. */
    suspend fun fetch(job: CampusJob): List<String> = job.files.map { f ->
        val file = load(job, f)
        try {
            when (val result = importer.import(listOf(Uri.fromFile(file)))) {
                is ImportResult.Ready -> result.document.id.also { wishes.put(it, PrintWish(job.copies, if (job.color) ColorMode.COLOR else ColorMode.MONO, job.twoSided)) }
                is ImportResult.Failed -> throw PrintException(result.error)
                is ImportResult.Locked -> throw PrintException(PrintError.PasswordNeeded)
                is ImportResult.HandOff -> throw PrintException(PrintError.UnsupportedFile(result.name))
            }
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }

    private suspend fun load(job: CampusJob, file: CampusFile): File {
        val (_, data) = Campus.file(ask("/api/desk/data", mapOf("id" to job.id, "file" to file.id)))
        return withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, "campus/${UUID.randomUUID()}").apply { mkdirs() }
            val ending = file.ext.filter { it.isLetterOrDigit() }.ifEmpty { file.name.substringAfterLast('.', "pdf") }
            val name = file.name.substringBeforeLast('.').ifBlank { "File" }.asFileName()
            try {
                File(folder, "$name.$ending").apply { writeBytes(Base64.decode(data, Base64.DEFAULT)) }
            } catch (e: IllegalArgumentException) {
                throw IOException("The file did not arrive complete", e)
            }
        }
    }

    /** Asks the desk. When its pass has run out, the phone signs in again with the password that it keeps. */
    private suspend fun ask(path: String, body: Map<String, Any?>): String {
        val server = prefs.campus.first().server.ifEmpty { throw CampusTrouble("Sign in to the print desk first.", UNKNOWN) }
        val first = Wire.post(server, Campus.request(path, body, who(), vault.get(SESSION).orEmpty()))
        try {
            Campus.check(first)
            return first
        } catch (e: CampusTrouble) {
            if (e.status != UNKNOWN) throw e
        }
        val pin = vault.get(PIN) ?: throw CampusTrouble("Sign in to the print desk again.", UNKNOWN)
        val session = Campus.session(Wire.post(server, Campus.request("/api/login", mapOf("pin" to pin), who(), "")))
        vault.put(SESSION, session)
        return Wire.post(server, Campus.request(path, body, who(), session))
    }

    /** The desk tells its visitors apart by a number that each of them has made up. */
    private suspend fun who(): String = vault.get(WHO) ?: UUID.randomUUID().toString().replace("-", "").also { vault.put(WHO, it) }

    private companion object {
        const val PIN = "campus.pin"
        const val SESSION = "campus.session"
        const val WHO = "visitor.campus"
        const val UNKNOWN = 401
    }
}
