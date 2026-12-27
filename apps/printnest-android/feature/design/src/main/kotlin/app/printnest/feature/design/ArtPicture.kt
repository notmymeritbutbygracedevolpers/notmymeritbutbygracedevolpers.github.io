package app.printnest.feature.design

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import app.printnest.core.design.Ornament
import app.printnest.render.design.DesignPainter
import app.printnest.render.design.PhotoShelf
import app.printnest.render.design.Typefaces
import java.io.File
import kotlin.math.min
import app.printnest.core.design.Box as Area

/** A drawing of the collection as a small picture. */
@Composable
internal fun ArtPicture(art: Ornament, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val painter = remember { DesignPainter(Typefaces(context), PhotoShelf({ File(it) }, 1)) }
    Canvas(modifier) {
        val w = min(FIELD, FIELD * art.ratio)
        val h = w / art.ratio
        drawIntoCanvas { painter.draw(it.nativeCanvas, art.draw(Area((FIELD - w) / 2, (FIELD - h) / 2, w, h), art.colors), size.width / FIELD) }
    }
}

private const val FIELD = 60f
