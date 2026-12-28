package app.printnest.core.parts

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.printnest.core.design.Design
import app.printnest.core.design.DesignPage
import app.printnest.core.design.Frame
import app.printnest.core.design.Op
import app.printnest.core.design.Ornament
import app.printnest.core.design.Scene
import app.printnest.core.design.TextItem
import app.printnest.core.design.TextLook
import app.printnest.render.design.DesignPainter
import app.printnest.render.design.PhoneStudio
import app.printnest.render.design.PhotoShelf
import app.printnest.render.design.RealPictures
import app.printnest.render.design.Typefaces
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.printnest.core.design.Box as Area

/** Something that is drawn in steps, on a field that is [width] units wide. */
@Composable
fun Drawn(ops: List<Op>, width: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val painter = remember { DesignPainter(Typefaces.of(context), PhotoShelf(context, { File(it) }, SMALL_KB)) }
    Canvas(modifier) { drawIntoCanvas { painter.draw(it.nativeCanvas, ops, size.width / width) } }
}

/** A drawing of the collection as a small picture. */
@Composable
fun ArtPicture(art: Ornament, modifier: Modifier = Modifier) {
    val ops = remember(art) {
        val w = min(FIELD, FIELD * art.ratio)
        val h = w / art.ratio
        art.draw(Area((FIELD - w) / 2, (FIELD - h) / 2, w, h), art.colors)
    }
    Drawn(ops, FIELD, modifier)
}

/** One line of letters the way they will look in a design. [ratio] is the width of the field divided by its height. */
@Composable
fun LetterSample(text: String, look: TextLook, ratio: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val ops = remember(text, look, ratio) {
        val high = FIELD / ratio
        val item = TextItem(1, Frame(2f, 1f, FIELD - 4f, high - 2f), text, look.copy(size = high * 0.6f, wrap = false, line = 1.2f))
        val design = Design("", FIELD, high, listOf(DesignPage(listOf(item))))
        listOfNotNull(Scene(PhoneStudio(Typefaces.of(context)) { File(it) }).item(item, design))
    }
    Drawn(ops, FIELD, modifier)
}

/** A layout or a card as it looks before anything is filled in. */
@Composable
fun DesignSample(design: Design, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val ops = remember(design) { Scene(PhoneStudio(Typefaces.of(context)) { File(it) }).page(design, 0) }
    Drawn(ops, design.width, modifier)
}

/** A picture that comes with the app: a frame, flowers, a background. [hue] shows it in other colours. */
@Composable
fun RealPicture(name: String, modifier: Modifier = Modifier, hue: Int = 0, scale: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current.applicationContext
    val picture by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { RealPictures.decode(context, name, THUMB) } }
    picture?.let { Image(it.asImageBitmap(), null, modifier, contentScale = scale, colorFilter = if (hue == 0) null else ColorFilter.colorMatrix(ColorMatrix(DesignPainter.hue(hue).array))) }
}

private const val FIELD = 60f
private const val SMALL_KB = 2_048
private const val THUMB = 36_000
