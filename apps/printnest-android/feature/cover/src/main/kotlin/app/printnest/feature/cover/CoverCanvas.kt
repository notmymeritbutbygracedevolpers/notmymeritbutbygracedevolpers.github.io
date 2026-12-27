package app.printnest.feature.cover

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.printnest.core.policy.Cover
import app.printnest.core.ui.Inks
import app.printnest.render.cover.CoverPainter

/**
 * The cover as it will be printed. The same painter draws the screen, the PDF and the picture files, so all of them are
 * equal to the dot. With [onMove] the texts can be pulled to another place. It gets percent of the page.
 */
@Composable
internal fun CoverCanvas(
    cover: Cover, painter: CoverPainter, modifier: Modifier = Modifier, background: Bitmap? = null, outlines: Boolean = false, part: Int = -1, onChoose: ((Int) -> Unit)? = null, onStart: () -> Unit = {}, onMove: ((Int, Float, Float) -> Unit)? = null,
) {
    val now by rememberUpdatedState(cover)
    val choose by rememberUpdatedState(onChoose)
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val chosen by rememberUpdatedState(part)
    val touch = if (onChoose == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val f = Cover.WIDTH / size.width.toFloat()
            // The text that is picked already wins, so that it can be pulled out from under another one.
            val corners = painter.corners(now)
            fun over(i: Int, slack: Float) = corners.getOrNull(i)?.let { CoverPainter.holds(it, down.position.x * f, down.position.y * f, slack) } == true
            val hit = if (over(chosen, SLACK)) chosen else corners.indices.lastOrNull { over(it, 0f) } ?: corners.indices.lastOrNull { over(it, SLACK) } ?: -1
            var last = down.position
            var going = false
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) break
                val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!finger.pressed) {
                    if (!going) {
                        choose?.invoke(hit)
                        finger.consume()
                    }
                    break
                }
                if (hit < 0 || move == null) continue
                if (!going && (finger.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    going = true
                    choose?.invoke(hit)
                    start()
                }
                if (going) {
                    val step = finger.position - last
                    move?.invoke(hit, step.x / size.width * 100, step.y / size.height * 100)
                    finger.consume()
                }
                last = finger.position
            }
        }
    }
    val label = stringResource(R.string.cover_policy_cover)
    Canvas(modifier.aspectRatio(Cover.WIDTH / Cover.HEIGHT.toFloat()).shadow(8.dp).background(Color.White).then(touch), label) {
        val scale = size.width / Cover.WIDTH
        drawIntoCanvas { painter.draw(it.nativeCanvas, cover, scale, background, outlines) }
        painter.corners(cover).getOrNull(part)?.let { c ->
            val p = (0..3).map { Offset(c[2 * it] * scale, c[2 * it + 1] * scale) }
            drawPath(Path().apply { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() }, Inks.Magenta, style = Stroke(2.dp.toPx()))
        }
    }
}

private const val SLACK = 16f
