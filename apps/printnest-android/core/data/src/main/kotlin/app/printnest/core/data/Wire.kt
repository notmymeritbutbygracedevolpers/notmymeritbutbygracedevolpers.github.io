package app.printnest.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Talks to the user's own Google script or print desk. Only over https, and only when the user has set that up. */
object Wire {
    private const val MOST_BYTES = 64 * 1024 * 1024
    private const val CONNECT_MS = 20_000

    /** A script of Google can think for a while, above all when it takes a large file. */
    private const val READ_MS = 120_000

    suspend fun get(address: String): String = call(address, null)

    /** Google answers from another address of its own, and the connection follows it there by itself. */
    suspend fun post(address: String, body: String): String = call(address, body)

    private suspend fun call(address: String, body: String?): String = runInterruptible(Dispatchers.IO) {
        val line = open(address)
        try {
            line.connectTimeout = CONNECT_MS
            line.readTimeout = READ_MS
            line.setRequestProperty("Accept", "application/json, text/html")
            if (body != null) {
                line.doOutput = true
                line.setRequestProperty("Content-Type", "text/plain;charset=utf-8")
                line.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = line.responseCode
            if (code !in 200..299) throw IOException("The other side answered with $code")
            line.inputStream.use { String(read(it)) }
        } finally {
            line.disconnect()
        }
    }

    private fun open(address: String): HttpURLConnection {
        val url = try {
            URL(address.trim())
        } catch (e: MalformedURLException) {
            throw IOException("This is no web address", e)
        }
        return url.openConnection() as? HttpsURLConnection ?: throw IOException("Only addresses with https are used")
    }

    private fun read(from: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val part = ByteArray(32 * 1024)
        while (true) {
            val n = from.read(part)
            if (n < 0) return out.toByteArray()
            out.write(part, 0, n)
            if (out.size() > MOST_BYTES) throw IOException("The answer is too large")
        }
    }
}
