package app.printnest.print.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import app.printnest.core.data.PrinterRepository
import app.printnest.print.service.news.Arrivals
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.system.exitProcess

/**
 * Carries what the user has set up from PrintNest into PrintNest Hub on the same phone: seals, covers, designs, signatures, what the reader of
 * policies has learnt, settings and printers. Logins stay behind, because their key never leaves the app that has made it.
 */
@Singleton
class Handover @Inject constructor(@ApplicationContext private val context: Context, private val printers: PrinterRepository) {
    /** The package of PrintNest, seen from the hub. Null in PrintNest itself, and when it is not on this phone. */
    val giver: String?
        get() {
            val name = context.packageName.removeSuffix(Arrivals.HUB)
            return if (name == context.packageName) null else try {
                context.packageManager.getPackageInfo(name, 0)
                name
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }

    /** The question to PrintNest. It shows it to the user, and answers with the address of a file. */
    fun question(): Intent = Intent(ACTION).setPackage(giver)

    suspend fun pack(out: OutputStream) = withContext(Dispatchers.IO) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(PRINTERS))
            zip.write(printers.pack().toByteArray())
            zip.closeEntry()
            for (name in THINGS) File(context.filesDir, name).walkTopDown().filter { it.isFile }.forEach { f ->
                zip.putNextEntry(ZipEntry(f.relativeTo(context.filesDir).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Puts everything into its place. The app has to be started again afterwards, because it holds these things in its memory. */
    suspend fun unpack(input: InputStream) = withContext(Dispatchers.IO) {
        val fresh = File(context.cacheDir, "handover")
        fresh.deleteRecursively()
        if (!fresh.mkdirs()) throw IOException("There is no room for the things of the other app")
        var list = ""
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                val target = File(fresh, entry.name)
                when {
                    entry.name == PRINTERS -> list = zip.readBytes().decodeToString()
                    // Only the places that are known here are filled, and no name may lead out of them.
                    entry.isDirectory || THINGS.none { entry.name == it || entry.name.startsWith("$it/") } || !target.canonicalPath.startsWith(fresh.canonicalPath + File.separator) -> Unit
                    else -> {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }
        if (list.isEmpty()) throw IOException("The file of the other app is not complete")
        printers.unpack(list)
        for (name in THINGS) {
            val from = File(fresh, name)
            if (from.exists()) from.copyRecursively(File(context.filesDir, name).also { it.parentFile?.mkdirs() }, overwrite = true)
        }
        fresh.deleteRecursively()
    }

    /** Starts the app from the beginning, so that everything is read anew. */
    fun restart() {
        val first = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component ?: return
        context.startActivity(Intent.makeRestartActivityTask(first))
        exitProcess(0)
    }

    companion object {
        const val ACTION = "app.printnest.action.HAND_OVER"
        private const val PRINTERS = "printers.json"
        private val THINGS = listOf("covers.json", "lessons.txt", "signs", "designs", "datastore/settings.preferences_pb")
    }
}
