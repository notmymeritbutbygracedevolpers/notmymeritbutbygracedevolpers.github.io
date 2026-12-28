package app.printnest.hub.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.URLUtil
import app.printnest.core.hub.PageFile
import app.printnest.core.model.asFileName
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.io.IOException
import java.net.URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection

/** Fetches the files that a portal gives out, with the session of the page in which the user has signed in. */
@Singleton
class PortalFiles @Inject constructor(@ApplicationContext private val context: Context) {
    /**
     * Fetches [address] the way a browser does. Null when the portal has answered with a page instead of a file: the
     * session is over then, or the file can only be fetched from within the page.
     */
    suspend fun fetch(address: String, agent: String, from: String, disposition: String, mime: String): File? = runInterruptible(Dispatchers.IO) {
        var at = address
        repeat(MOST_JUMPS) {
            val line = URL(at).openConnection() as? HttpsURLConnection ?: throw IOException("Only files from safe addresses are fetched")
            try {
                line.instanceFollowRedirects = false
                line.connectTimeout = CONNECT_MS
                line.readTimeout = READ_MS
                // The session belongs to the computer it came from. Each new address gets its own, and never that of another one.
                CookieManager.getInstance().getCookie(at)?.let { line.setRequestProperty("Cookie", it) }
                line.setRequestProperty("User-Agent", agent)
                line.setRequestProperty("Referer", from)
                line.setRequestProperty("Accept", "*/*")
                val code = line.responseCode
                if (code in 300..399) {
                    at = URL(URL(at), line.getHeaderField("Location") ?: throw IOException("The portal leads nowhere")).toString()
                    return@repeat
                }
                if (code !in 200..299) return@runInterruptible null
                val kind = line.contentType.orEmpty().substringBefore(';').trim().ifEmpty { mime }
                val named = place(URLUtil.guessFileName(at, line.getHeaderField("Content-Disposition") ?: disposition, kind))
                line.inputStream.use { from -> named.outputStream().use { from.copyTo(it) } }
                return@runInterruptible named.takeUnless { isPage(it) }
            } finally {
                line.disconnect()
            }
        }
        throw IOException("The portal leads in a circle")
    }

    /** Keeps a file that was fetched from inside the page. */
    suspend fun keep(file: PageFile, address: String, disposition: String): File? = runInterruptible(Dispatchers.IO) {
        place(URLUtil.guessFileName(address.removePrefix("blob:"), disposition, file.mime)).also { it.writeBytes(file.bytes) }.takeUnless { isPage(it) }
    }

    private fun place(name: String): File = File(context.cacheDir, "portal/${UUID.randomUUID()}").apply { mkdirs() }.resolve(name.asFileName().ifBlank { "file" })

    /** Excel lists of portals are often web pages with a table inside, so only a real page without a table counts as one. */
    private fun isPage(file: File): Boolean {
        val head = file.inputStream().use { s -> ByteArray(HEAD).let { b -> String(b, 0, s.read(b).coerceAtLeast(0), Charsets.ISO_8859_1) } }.lowercase()
        val page = "<html" in head || "<!doctype html" in head
        return (page && "<table" !in file.readText().lowercase()).also { if (it) file.delete() }
    }

    private companion object {
        const val MOST_JUMPS = 8
        const val CONNECT_MS = 20_000
        const val READ_MS = 90_000
        const val HEAD = 2048
    }
}
