package app.printnest.feature.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.LocalExtras
import app.printnest.render.FileKind
import app.printnest.render.FoundFile
import app.printnest.render.ImageTools
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

/** The icon of a document that was opened before. */
internal fun lookOf(kind: String): Int = when (kind) {
    "PHOTO" -> Ui.drawable.ic_image
    "SCAN" -> Ui.drawable.ic_document_scanner
    "WEB" -> Ui.drawable.ic_language
    "CREATED" -> Ui.drawable.ic_auto_awesome_mosaic
    "OFFICE" -> Ui.drawable.ic_article
    "PDF" -> Ui.drawable.ic_picture_as_pdf
    else -> Ui.drawable.ic_description
}

internal fun lookOf(kind: FileKind): Int = when (kind) {
    FileKind.PDF -> Ui.drawable.ic_picture_as_pdf
    FileKind.IMAGE -> Ui.drawable.ic_image
    FileKind.XLSX, FileKind.CSV -> Ui.drawable.ic_table_chart
    FileKind.DOCX, FileKind.PPTX, FileKind.RTF, FileKind.OLD_OFFICE -> Ui.drawable.ic_article
    else -> Ui.drawable.ic_description
}

@Composable
internal fun HomeViewModel.pictureOf(r: RecentEntity): Bitmap? {
    val picture by produceState<Bitmap?>(null, r.documentId) { value = thumb(r.documentId) }
    return picture
}

private val shelf = LruCache<String, Bitmap>(160)

/** Photos and PDFs show themselves. Other files have an icon until they are opened. */
@Composable
internal fun pictureOf(f: FoundFile): Bitmap? {
    val context = LocalContext.current
    val key = "${f.uri}|${f.modified}"
    val picture by produceState(shelf.get(key), key) { if (value == null && (f.kind == FileKind.IMAGE || f.kind == FileKind.PDF)) value = small(context, f)?.also { shelf.put(key, it) } }
    return picture
}

/** A quick swipe through the list must not open dozens of files at the same time. */
private val DRAWING = Dispatchers.IO.limitedParallelism(3)

private suspend fun small(context: Context, f: FoundFile): Bitmap? = withContext(DRAWING) {
    try {
        shielded({ IOException(it) }) {
            val file = f.uri.takeIf { it.scheme == "file" }?.path?.let(::File)
            when {
                file == null -> DocumentsContract.getDocumentThumbnail(context.contentResolver, f.uri, Point(THUMB_PX, THUMB_PX), null)
                f.kind == FileKind.IMAGE -> ImageTools.decode(file, THUMB_PX * THUMB_PX)
                !PdfOutput.isSafe(file, context.cacheDir) -> null
                else -> PdfPages.open(file).use { p -> p.sizes.firstOrNull()?.let { SheetRenderer.preview(p, PdfOutput.wholePage(0, it), THUMB_PX, PreviewLook.Color) } }
            }
        }
    } catch (_: IOException) {
        // This app does not draw small pictures of its files. The list shows an icon instead.
        null
    } catch (_: PrintException) {
        // The file is damaged or locked. It says so when it is opened.
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}

@Composable
internal fun Thumb(@DrawableRes icon: Int, picture: Bitmap?, modifier: Modifier = Modifier) {
    val (container, content) = LocalExtras.current.tiles[icon % LocalExtras.current.tiles.size]
    Box(modifier.clip(MaterialTheme.shapes.small).background(container), contentAlignment = Alignment.Center) {
        if (picture != null) Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) else Glyph(icon, tint = content)
    }
}

private const val THUMB_PX = 260
