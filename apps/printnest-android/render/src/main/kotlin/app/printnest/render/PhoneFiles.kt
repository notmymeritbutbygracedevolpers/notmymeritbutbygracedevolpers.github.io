package app.printnest.render

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.printnest.core.model.shielded
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * All documents and pictures of the phone, but only when the user has switched this on. Without it the app still works
 * with files that are chosen one by one. The files are only listed here. Nothing is sent anywhere.
 */
@Singleton
class PhoneFiles @Inject constructor(@ApplicationContext private val context: Context) {
    private val home: File get() = Environment.getExternalStorageDirectory()

    val allowed: Boolean
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** The page of the settings with the switch for this app. Null on Android 10 and older, where a normal question is enough. */
    @SuppressLint("InlinedApi")
    fun settings(): Intent? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else {
        val own = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
        if (own.resolveActivity(context.packageManager) != null) own else Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    }

    /**
     * The newest files first, up to [limit] papers and as many photos. A day with hundreds of photos would otherwise push
     * last week's papers off the list. Folders where new files arrive are read directly, because Android's own list is often late.
     */
    suspend fun newest(limit: Int = MAX_SHOWN): List<FoundFile> = withContext(Dispatchers.IO) {
        if (!allowed) return@withContext emptyList()
        val found = LinkedHashMap<String, FoundFile>()
        for ((path, name) in FOLDERS) walk(File(home, path), name, if (path.isEmpty()) 0 else MAX_DEPTH, found)
        for (file in listed()) found.putIfAbsent(file.uri.path.orEmpty(), file)
        val (photos, papers) = found.values.sortedByDescending { it.modified }.partition { it.kind == FileKind.IMAGE }
        (photos.take(limit) + papers.take(limit)).sortedByDescending { it.modified }
    }

    private suspend fun walk(folder: File, name: String, depth: Int, found: MutableMap<String, FoundFile>) {
        currentCoroutineContext().ensureActive()
        for (f in folder.listFiles().orEmpty()) {
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) {
                if (depth > 0) walk(f, name, depth - 1, found)
                continue
            }
            val kind = FileKind.guess(f.name, "")
            if (kind != FileKind.UNKNOWN && f.length() > 0) found[f.path] = FoundFile(Uri.fromFile(f), f.name, kind, "", f.length(), f.lastModified(), name)
        }
    }

    /** What Android itself knows, for files in all other folders. */
    private fun listed(): List<FoundFile> = try {
        shielded({ IOException(it) }) {
            val columns = arrayOf(MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.SIZE, MediaStore.Files.FileColumns.DATE_MODIFIED)
            context.contentResolver.query(MediaStore.Files.getContentUri("external"), columns, "${MediaStore.Files.FileColumns.SIZE} > 0", null, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")?.use(::pick).orEmpty()
        }
    } catch (_: IOException) {
        // Android's list is being rebuilt. The folders that were read directly are enough for now.
        emptyList()
    }

    /** Goes through the list, newest first, until there are enough papers and enough photos. */
    private fun pick(rows: Cursor): List<FoundFile> = buildList {
        var photos = 0
        var papers = 0
        while (rows.moveToNext() && (photos < MAX_SHOWN || papers < MAX_SHOWN)) {
            val file = File(rows.getString(0) ?: continue)
            val kind = FileKind.guess(file.name, "")
            if (kind == FileKind.UNKNOWN || "/." in file.path || "/Android/data/" in file.path) continue
            if ((if (kind == FileKind.IMAGE) photos++ else papers++) >= MAX_SHOWN) continue
            add(FoundFile(Uri.fromFile(file), file.name, kind, "", rows.getLong(1), rows.getLong(2) * 1000, file.parentFile?.name.orEmpty()))
        }
    }

    /** Tells when files have come or gone. */
    fun changes(): Flow<Unit> = callbackFlow {
        val watcher = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, watcher)
        awaitClose { context.contentResolver.unregisterContentObserver(watcher) }
    }.conflate()

    private companion object {
        const val MAX_SHOWN = 400
        const val MAX_DEPTH = 3
        const val WA = "WhatsApp/Media/WhatsApp Documents"
        const val WB = "WhatsApp Business/Media/WhatsApp Business Documents"
        val FOLDERS = listOf(
            "Download" to "Downloads", "Documents" to "Documents", "Android/media/com.whatsapp/$WA" to "WhatsApp", "Android/media/com.whatsapp.w4b/$WB" to "WhatsApp Business", WA to "WhatsApp", WB to "WhatsApp Business",
            "Telegram/Telegram Documents" to "Telegram", "Android/media/org.telegram.messenger/Telegram/Telegram Documents" to "Telegram", "" to "Phone",
        )
    }
}
