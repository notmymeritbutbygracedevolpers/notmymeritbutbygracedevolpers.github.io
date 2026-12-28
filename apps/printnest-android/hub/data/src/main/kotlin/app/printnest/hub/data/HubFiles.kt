package app.printnest.hub.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.util.LruCache
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.render.ImageTools
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The papers and photos of the clients. They lie in the private storage of the app, where no other app can look. */
@Singleton
class HubFiles @Inject constructor(@ApplicationContext private val context: Context) {
    private val home = File(context.filesDir, "hub")
    private val small = object : LruCache<String, Bitmap>(SHELF_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /** Only plain names lead to a file, whatever stands in the sheet. */
    fun file(name: String): File? = if (PLAIN.matches(name)) File(home, name) else null

    fun has(name: String): Boolean = file(name)?.exists() == true

    /** Keeps a copy of a picture in a sensible size, turned upright. Gives its name. */
    suspend fun keep(picture: Uri): String = withContext(Dispatchers.IO) { save(ImageTools.decode(context, picture, MOST_PIXELS)) }

    suspend fun keep(picture: Bitmap): String = withContext(Dispatchers.IO) { save(picture) }

    private fun save(picture: Bitmap): String {
        val name = newId() + ".jpg"
        home.mkdirs()
        try {
            ImageTools.saveJpeg(picture, File(home, name), QUALITY)
        } catch (e: IOException) {
            throw PrintException(PrintError.StorageFull, e)
        }
        return name
    }

    /** Keeps a copy of any other file, with its own ending. */
    suspend fun keep(source: File, ending: String): String = withContext(Dispatchers.IO) {
        val name = newId() + "." + ending.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "bin" }
        home.mkdirs()
        source.copyTo(File(home, name), overwrite = true)
        name
    }

    suspend fun write(name: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val target = file(name) ?: throw IOException("This name cannot be used")
        home.mkdirs()
        target.writeBytes(bytes)
    }

    suspend fun delete(name: String) = withContext(Dispatchers.IO) { file(name)?.delete() ?: false }

    /** A picture that is about [side] dots wide. PDFs have none. */
    suspend fun picture(name: String, side: Int): Bitmap? {
        val key = "$name|$side"
        small[key]?.let { return it }
        val file = file(name)?.takeIf { it.extension != "pdf" } ?: return null
        return withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext null
            try {
                shielded({ IOException(it) }) {
                    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, size)
                    var sample = 1
                    while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= side) sample *= 2
                    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                }?.also { small.put(key, it) }
            } catch (_: IOException) {
                // The list shows the letters of the name instead.
                null
            } catch (_: OutOfMemoryError) {
                small.evictAll()
                null
            }
        }
    }

    /** The large picture that somebody has in the contacts of the phone. Null when there is none, or when the contacts may not be read. */
    suspend fun contactPhoto(key: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            shielded({ IOException(it) }) {
                val person = contact(key) ?: return@shielded null
                ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, person, true)?.use { BitmapFactory.decodeStream(it) }
            }
        } catch (_: IOException) {
            null
        }
    }

    /** The place of a contact. Its number can change when contacts are joined, but the [key] still leads there. */
    fun contact(key: String): Uri? {
        if (key.isEmpty()) return null
        val look = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, Uri.encode(key))
        return ContactsContract.Contacts.lookupContact(context.contentResolver, look)?.let { ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, ContentUris.parseId(it)) }
    }

    private companion object {
        val PLAIN = Regex("^[A-Za-z0-9-]{8,60}\\.[a-z0-9]{2,5}$")
        const val SHELF_KB = 24 * 1024
        const val MOST_PIXELS = 7_000_000
        const val QUALITY = 90
    }
}
