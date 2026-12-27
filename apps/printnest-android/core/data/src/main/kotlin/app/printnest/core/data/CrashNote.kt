package app.printnest.core.data

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlin.system.exitProcess

/**
 * When the app ends because of an error, the technical reason is written into a small file on this phone. The next start
 * shows it, and only the user can hand it on. Nothing is sent by itself.
 */
object CrashNote {
    private const val FILE = "last-problem.txt"
    private const val MOST = 12_000

    private fun file(context: Context) = File(context.filesDir, FILE)

    /** Called once when the app starts. */
    fun watch(context: Context, version: String) {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                file(context).writeText("PrintNest $version, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n${DateFormat.getDateTimeInstance().format(Date())}\n\n${Log.getStackTraceString(error).take(MOST)}")
            } catch (_: IOException) {
                // The phone is full. The app ends anyway, only without a note.
            }
            if (before != null) before.uncaughtException(thread, error) else exitProcess(1)
        }
    }

    fun read(context: Context): String? = try {
        file(context).takeIf { it.exists() }?.readText()?.ifBlank { null }
    } catch (_: IOException) {
        null
    }

    fun clear(context: Context) {
        file(context).delete()
    }
}
