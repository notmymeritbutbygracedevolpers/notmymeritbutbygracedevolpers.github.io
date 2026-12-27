package app.printnest.render.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.printnest.render.ImageTools
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Signatures, seals and other small pictures that are put on pages. They are drawn once and stay on this phone. */
@Singleton
class Signs @Inject constructor(@ApplicationContext private val context: Context) {
    private val folder = File(context.filesDir, "signs")
    private val held = HashMap<String, Bitmap>()

    /** The names of the saved signatures, the newest one first. */
    suspend fun signatures(): List<String> = withContext(Dispatchers.IO) { folder.listFiles { f -> f.name.startsWith(SIGN) }.orEmpty().sortedByDescending { it.lastModified() }.map { it.name } }

    @Synchronized
    fun load(name: String): Bitmap? = held[name] ?: File(folder, name).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.also { held[name] = it }

    /** Keeps a drawn signature. Its background stays clear. */
    suspend fun addSignature(picture: Bitmap): String = keep("$SIGN${UUID.randomUUID()}.png", picture)

    /** Takes a picture of another app, made small enough for a page. */
    suspend fun addPicture(uri: Uri): String {
        val picture = withContext(Dispatchers.IO) { ImageTools.decode(context, uri, PIXELS) }
        return keep("picture-${UUID.randomUUID()}.png", picture)
    }

    private suspend fun keep(name: String, picture: Bitmap): String = withContext(Dispatchers.IO) {
        folder.mkdirs()
        File(folder, name).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        name
    }

    suspend fun delete(name: String) = withContext(Dispatchers.IO) { File(folder, name).delete() }

    private companion object {
        const val SIGN = "sign-"
        const val PIXELS = 2_000_000
    }
}
