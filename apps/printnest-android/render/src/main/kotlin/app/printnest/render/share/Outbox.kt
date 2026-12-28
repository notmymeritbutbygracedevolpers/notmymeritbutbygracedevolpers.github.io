package app.printnest.render.share

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.CalendarContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.model.asFileName
import app.printnest.core.model.shielded
import app.printnest.core.policy.Day
import app.printnest.core.policy.PhoneNumbers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** WhatsApp comes in two versions, and some people have both. */
enum class WhatsApp(val label: String, val packageName: String) { NORMAL("WhatsApp", "com.whatsapp"), BUSINESS("WhatsApp Business", "com.whatsapp.w4b") }

/** Hands files on: to the Downloads folder, to the gallery, to WhatsApp or to any other app. */
@Singleton
class Outbox @Inject constructor(@ApplicationContext private val context: Context) {
    private val root = File(context.cacheDir, "shared")

    /** A new place for a file that is going to be handed on. Copies older than a day are thrown away. */
    fun target(name: String): File {
        root.listFiles().orEmpty().filter { System.currentTimeMillis() - it.lastModified() > DAY }.forEach { it.deleteRecursively() }
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        return File(File(root, UUID.randomUUID().toString()).apply { mkdirs() }, name.substring(0, dot).asFileName() + name.substring(dot))
    }

    private fun uri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    private fun send(files: List<File>, mime: String, text: String): Intent {
        val uris = ArrayList(files.map { uri(it) })
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        intent.type = mime
        if (text.isNotBlank()) intent.putExtra(Intent.EXTRA_TEXT, text)
        // Android only passes the right to read on for files that are named here as well.
        intent.clipData = android.content.ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        return intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** The share sheet of Android. */
    fun share(files: List<File>, mime: String, title: String, text: String = ""): Intent = Intent.createChooser(send(files, mime, text), title)

    fun installed(): List<WhatsApp> = WhatsApp.entries.filter { app ->
        try {
            context.packageManager.getPackageInfo(app.packageName, 0) != null
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Opens WhatsApp with the files. With a [number] it opens the chat with that person at once. WhatsApp has never
     * documented this, so a version that does not know it shows its own list of chats, which works too.
     */
    fun whatsApp(app: WhatsApp, files: List<File>, mime: String, number: String, text: String = ""): Intent {
        val intent = send(files, mime, text).setPackage(app.packageName)
        if (number.isNotBlank()) intent.putExtra("jid", PhoneNumbers.international(number) + "@s.whatsapp.net")
        return intent
    }

    /** Opens the chat with somebody and writes [text] into its field. It is sent when the user presses the arrow there. */
    fun chat(app: WhatsApp, number: String, text: String): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${if (number.isBlank()) "" else PhoneNumbers.international(number)}?text=${Uri.encode(text)}")).setPackage(app.packageName)

    /** The page of the phone's calendar for a new entry on a whole [day]. The user looks at it and saves it. */
    fun calendar(title: String, text: String, day: Day): Intent {
        val from = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(day.year, day.month - 1, day.day) }.timeInMillis
        return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, from).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, from + DAY)
            .putExtra(CalendarContract.Events.TITLE, title).putExtra(CalendarContract.Events.DESCRIPTION, text)
    }

    /** True when Android wants to be asked before files can be saved. Only versions up to 9 do. */
    val savingNeedsPermission: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    /** Puts a copy into Downloads or Pictures, in a folder called PrintNest. Returns the folder and the name. Throws [PrintException]. */
    suspend fun save(file: File, name: String, mime: String): String = withContext(Dispatchers.IO) {
        val picture = mime.startsWith("image/") && mime != "image/svg+xml"
        val folder = "${if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS}/PrintNest"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) shielded({ IOException("Android did not accept the file", it) }) { store(file, name, mime, folder, picture) } else storeOld(file, name, folder)
        } catch (e: IOException) {
            throw PrintException(e.asFileError(), e)
        }
        "$folder/$name"
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun store(file: File, name: String, mime: String, folder: String, picture: Boolean) {
        val shelf = if (picture) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) else MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val place = named(name, values) { context.contentResolver.insert(shelf, it) } ?: throw IOException("Android gave no place for the file")
        try {
            shielded({ IOException("Android did not keep the file", it) }) {
                (context.contentResolver.openOutputStream(place) ?: throw IOException("The place cannot be written to")).use { out -> file.inputStream().use { it.copyTo(out) } }
                named(name, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }) { context.contentResolver.update(place, it, null, null) }
            }
        } catch (e: IOException) {
            context.contentResolver.delete(place, null, null)
            throw e
        }
    }

    /** Android refuses the 33rd file with the same [name], some versions at the start and others at the end. Then the time becomes a part of it. */
    private fun <T> named(name: String, values: ContentValues, action: (ContentValues) -> T): T = try {
        action(values)
    } catch (_: IllegalStateException) {
        // "Failed to build unique file"
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val time = SimpleDateFormat(" yyyy-MM-dd HH-mm-ss", Locale.ROOT).format(Date())
        action(values.apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name.substring(0, dot) + time + name.substring(dot)) })
    }

    @Suppress("DEPRECATION")
    private fun storeOld(file: File, name: String, folder: String) {
        val place = File(Environment.getExternalStorageDirectory(), folder).apply { mkdirs() }
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val target = generateSequence(1) { it + 1 }.map { n -> File(place, if (n == 1) name else "${name.substring(0, dot)} ($n)${name.substring(dot)}") }.first { !it.exists() }
        file.copyTo(target)
        MediaScannerConnection.scanFile(context, arrayOf(target.path), null, null)
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
