package app.printnest.render.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import app.printnest.core.design.Design
import app.printnest.core.design.DesignCodec
import app.printnest.core.design.Scene
import app.printnest.core.design.SvgPhoto
import app.printnest.core.design.SvgWriter
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.render.CanvasPage
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImageTools
import app.printnest.render.PdfSqueeze
import app.printnest.render.PreparedDocument
import app.printnest.render.takeCopy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A design that was made earlier, as it is shown in a list. */
data class SavedDesign(val id: String, val name: String, val template: String, val modified: Long, val pages: Int)

enum class PictureFormat(val label: String, val extension: String, val mime: String) {
    PDF("PDF", "pdf", "application/pdf"), PNG("PNG", "png", "image/png"), JPG("JPG", "jpg", "image/jpeg"), SVG("SVG", "svg", "image/svg+xml"), WEBP("WebP", "webp", "image/webp")
}

/** Keeps designs and their photos in the private folder of the app, and turns them into pages and files. */
@Singleton
class DesignStore @Inject constructor(@ApplicationContext private val context: Context, private val documents: DocumentStore) {
    private val root = File(context.filesDir, "designs")
    val typefaces = Typefaces(context)

    private fun folder(id: String): File {
        require(id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '-' }) { "Bad design id" }
        return File(root, id)
    }

    fun photo(id: String, name: String): File = File(folder(id), name)
    fun studio(id: String) = PhoneStudio(typefaces) { photo(id, it) }
    fun shelf(id: String, kilobytes: Int = SHELF_KB) = PhotoShelf({ photo(id, it) }, kilobytes)

    suspend fun list(): List<SavedDesign> = withContext(Dispatchers.IO) {
        root.listFiles().orEmpty().mapNotNull { f -> read(f.name)?.let { SavedDesign(f.name, it.name, it.template, File(f, FILE).lastModified(), it.pages.size) } }.sortedByDescending { it.modified }
    }

    private fun read(id: String): Design? = try {
        DesignCodec.read(File(folder(id), FILE).readText())
    } catch (_: IOException) {
        // A folder without a design comes from a design that was never saved.
        null
    }

    suspend fun load(id: String): Design? = withContext(Dispatchers.IO) { read(id) }

    fun newId(): String = UUID.randomUUID().toString()

    /** Saves in two steps, so that a full phone or an empty battery never leaves half a file. */
    suspend fun save(id: String, design: Design) = withContext(Dispatchers.IO) {
        val folder = folder(id).apply { mkdirs() }
        val fresh = File(folder, "$FILE.new")
        fresh.writeText(DesignCodec.write(design))
        if (!fresh.renameTo(File(folder, FILE))) throw IOException("The design could not be saved")
        // Photos that were replaced are not needed any more.
        val used = design.photos
        folder.listFiles().orEmpty().filter { it.name.startsWith(PHOTO) && it.name !in used && System.currentTimeMillis() - it.lastModified() > DAY }.forEach { it.delete() }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) { folder(id).deleteRecursively() }

    suspend fun duplicate(id: String): String? = withContext(Dispatchers.IO) {
        val design = read(id) ?: return@withContext null
        val next = newId()
        folder(id).copyRecursively(folder(next), overwrite = true)
        File(folder(next), FILE).writeText(DesignCodec.write(design.copy(name = design.name + " 2")))
        next
    }

    /** Takes a photo of another app into the design. Returns its name. Very large photos are made smaller, because paper cannot show more. */
    suspend fun addPhoto(id: String, uri: Uri): String = withContext(Dispatchers.IO) {
        folder(id).mkdirs()
        val name = "$PHOTO${UUID.randomUUID()}.jpg"
        context.takeCopy(uri, photo(id, name))
        ImageTools.usual(photo(id, name))
        ImageTools.ratio(photo(id, name))
        name
    }

    suspend fun addPhoto(id: String, picture: Bitmap): String = withContext(Dispatchers.IO) {
        folder(id).mkdirs()
        val name = "$PHOTO${UUID.randomUUID()}.jpg"
        ImageTools.saveJpeg(picture, photo(id, name), 96)
        name
    }

    // ---- Files ----

    private fun painter(id: String) = DesignPainter(typefaces, shelf(id))

    /** One page as a picture that is [width] pixels wide. */
    fun picture(id: String, design: Design, page: Int, width: Int, empties: Boolean, shelf: PhotoShelf = shelf(id)): Bitmap {
        val scale = width / design.width
        val bitmap = Bitmap.createBitmap(width, (design.height * scale).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        DesignPainter(typefaces, shelf).draw(Canvas(bitmap), Scene(studio(id), empties).page(design, page), scale)
        return bitmap
    }

    /** All pages as a PDF. Letters and drawings stay sharp at every size, photos are packed as JPEG. */
    fun writePdf(id: String, design: Design, out: File) {
        val scene = Scene(studio(id), empties = false)
        val painter = painter(id)
        val pages = design.pages.indices.map { i -> CanvasPage(design.width * POINTS, design.height * POINTS) { canvas -> painter.draw(canvas, scene.page(design, i), POINTS, PHOTO_DPI / 72f) } }
        val raw = File(out.path + ".raw")
        try {
            CanvasPdf.write(pages, raw)
            PdfSqueeze.photos(raw, out)
        } finally {
            raw.delete()
        }
    }

    /** Makes the design ready for printing. */
    suspend fun document(id: String, design: Design): PreparedDocument = documents.create(design.name.ifBlank { "Design" }, DocumentKind.CREATED) { out -> writePdf(id, design, out) }

    /** Writes one page, or all of them for a PDF, into [folder] and returns the files. */
    suspend fun export(id: String, design: Design, format: PictureFormat, pages: List<Int>, dpi: Int, folder: File): List<File> = withContext(Dispatchers.Default) {
        folder.mkdirs()
        val name = safe(design.name.ifBlank { "Design" })
        try {
            if (format == PictureFormat.PDF) return@withContext listOf(File(folder, "$name.pdf").also { writePdf(id, if (pages.size == design.pages.size) design else design.copy(pages = pages.map { design.pages[it] }), it) })
            pages.map { p ->
                val file = File(folder, if (pages.size == 1) "$name.${format.extension}" else "$name ${p + 1}.${format.extension}")
                if (format == PictureFormat.SVG) file.writeText(svg(id, design, p)) else picture(id, design, p, format, dpi, file)
                file
            }
        } catch (e: IOException) {
            throw PrintException(e.asFileError(), e)
        } catch (e: OutOfMemoryError) {
            throw PrintException(PrintError.NotEnoughMemory, e)
        }
    }

    private fun picture(id: String, design: Design, page: Int, format: PictureFormat, dpi: Int, file: File) {
        val wanted = design.width / 25.4f * dpi
        // A poster at full sharpness would need more memory than a phone has.
        val most = sqrt(MOST_PIXELS / (design.height / design.width))
        val bitmap = picture(id, design, page, minOf(wanted, most).roundToInt().coerceAtLeast(16), empties = false)
        file.outputStream().use { out ->
            when (format) {
                PictureFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                PictureFormat.WEBP -> {
                    @Suppress("DEPRECATION")
                    val type = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                    bitmap.compress(type, 92, out)
                }
                else -> bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
        }
        bitmap.recycle()
    }

    private fun svg(id: String, design: Design, page: Int): String {
        val photos = SvgWriter({ name ->
            val file = photo(id, name)
            if (!file.exists()) null else {
                val bitmap = ImageTools.decode(file, SVG_PIXELS)
                val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
                SvgPhoto(bitmap.width / bitmap.height.toFloat(), Base64.encodeToString(bytes, Base64.NO_WRAP))
            }
        }, { face -> Base64.encodeToString(typefaces.bytes(face), Base64.NO_WRAP) })
        return photos.write(design.width, design.height, Scene(studio(id), empties = false).page(design, page))
    }

    companion object {
        const val POINTS = 72f / 25.4f
        private const val FILE = "design.json"
        private const val PHOTO = "photo-"
        private const val DAY = 86_400_000L
        private const val SHELF_KB = 64 * 1024
        private const val PHOTO_DPI = 260f
        private const val MOST_PIXELS = 24_000_000f
        private const val SVG_PIXELS = 3_000_000

        /** A name that every file system takes. */
        fun safe(name: String): String = name.map { if (it.isLetterOrDigit() || it in " -_") it else '_' }.joinToString("").trim().take(60).ifBlank { "document" }
    }
}
