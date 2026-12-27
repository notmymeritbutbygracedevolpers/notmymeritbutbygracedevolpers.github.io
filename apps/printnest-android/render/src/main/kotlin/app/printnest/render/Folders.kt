package app.printnest.render

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.activity.result.contract.ActivityResultContract
import app.printnest.core.model.shielded
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** A folder that the user has connected. */
data class WatchedFolder(val uri: Uri, val name: String)

/** A file in a connected folder. */
data class FoundFile(val uri: Uri, val name: String, val kind: FileKind, val mime: String, val size: Long, val modified: Long, val folder: String)

/**
 * The newest files of folders that the user has picked. Android gives access to these folders only, so PrintNest needs
 * no storage permission and never sees anything else on the phone.
 */
@Singleton
class WatchedFolders @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver = context.contentResolver

    fun list(): List<WatchedFolder> = resolver.persistedUriPermissions.filter { it.isReadPermission }.map { WatchedFolder(it.uri, nameOf(it.uri)) }.sortedBy { it.name.lowercase() }

    fun add(uri: Uri) = asking { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    fun remove(folder: WatchedFolder) = asking { resolver.releasePersistableUriPermission(folder.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }

    private inline fun asking(change: () -> Unit) {
        try {
            change()
        } catch (_: SecurityException) {
            // The access was never given, or it has just been taken back. The list is read again after this and shows it.
        }
    }

    private fun nameOf(tree: Uri): String {
        val document = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = query(document, arrayOf(Document.COLUMN_DISPLAY_NAME)) { it.getString(0) }.firstOrNull()
        return name ?: DocumentsContract.getTreeDocumentId(tree).substringAfterLast('/').substringAfterLast(':')
    }

    /** Files that can be printed, newest first. Folders inside a folder are searched too. */
    suspend fun newest(limit: Int = MAX_SHOWN): List<FoundFile> = withContext(Dispatchers.IO) {
        list().flatMap { search(it) }.distinctBy { it.uri }.sortedByDescending { it.modified }.take(limit)
    }

    private suspend fun search(folder: WatchedFolder): List<FoundFile> {
        val found = ArrayList<FoundFile>()
        val open = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(folder.uri) to 0))
        var visited = 0
        while (open.isNotEmpty() && visited < MAX_FOLDERS && found.size < MAX_FILES) {
            currentCoroutineContext().ensureActive()
            val (id, depth) = open.removeFirst()
            visited++
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder.uri, id)
            query(children, COLUMNS) { c -> Row(c.getString(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3), c.getLong(4)) }.filter { !it.name.startsWith(".") }.forEach { row ->
                if (row.mime == Document.MIME_TYPE_DIR) {
                    if (depth < MAX_DEPTH) open.addLast(row.id to depth + 1)
                } else {
                    val kind = FileKind.guess(row.name, row.mime)
                    if (kind != FileKind.UNKNOWN) found += FoundFile(DocumentsContract.buildDocumentUriUsingTree(folder.uri, row.id), row.name, kind, row.mime, row.size, row.modified, folder.name)
                }
            }
        }
        return found
    }

    private class Row(val id: String, val name: String, val mime: String, val size: Long, val modified: Long)

    private fun <T> query(uri: Uri, columns: Array<String>, read: (android.database.Cursor) -> T): List<T> = try {
        shielded({ IOException(it) }) { resolver.query(uri, columns, null, null, null)?.use { c -> buildList { while (c.moveToNext()) add(read(c)) } }.orEmpty() }
    } catch (_: IOException) {
        // The folder is gone, or the access has been taken back in Settings.
        emptyList()
    }

    companion object {
        private val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
        private const val MAX_FOLDERS = 60
        private const val MAX_DEPTH = 3
        private const val MAX_FILES = 3_000
        private const val MAX_SHOWN = 200
        private const val STORAGE = "com.android.externalstorage.documents"

        /** Where WhatsApp keeps the documents that people send. The folder question of Android opens right there. */
        val WHATSAPP: Uri = DocumentsContract.buildDocumentUri(STORAGE, "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents")
        val DOCUMENTS: Uri = DocumentsContract.buildDocumentUri(STORAGE, "primary:Documents")
    }
}

/** Opens Android's own file list. It needs no permission, and several files can be chosen. */
class OpenFiles : ActivityResultContract<OpenFiles.Request, List<Uri>>() {
    /** [downloads] starts in the Downloads folder, where the newest file comes first. */
    class Request(val types: List<String>, val downloads: Boolean)

    override fun createIntent(context: Context, input: Request): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).apply {
        type = input.types.singleOrNull() ?: "*/*"
        if (input.types.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, input.types.toTypedArray())
        if (input.downloads) putExtra(DocumentsContract.EXTRA_INITIAL_URI, DOWNLOADS)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK || intent == null) return emptyList()
        val many = intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }.orEmpty()
        return many.ifEmpty { listOfNotNull(intent.data) }
    }

    companion object {
        private val DOWNLOADS: Uri = DocumentsContract.buildDocumentUri("com.android.providers.downloads.documents", "downloads")
        val PDF = listOf("application/pdf")
        val OFFICE = listOf(
            "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint", "application/rtf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "text/csv",
        )
        val ALL = PDF + OFFICE + listOf("image/*", "text/*", "application/postscript", "application/illustrator", "application/json", "application/xml", "application/octet-stream")
    }
}
