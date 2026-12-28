package app.printnest.core.parts

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.printnest.core.design.Guide
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.LocalExtras
import app.printnest.render.design.DesignPainter
import app.printnest.render.design.PhotoShelf
import app.printnest.render.design.Typefaces
import java.io.File

/** A small moving picture that shows what to do, without any words. */
@Composable
fun GuideArt(guide: Guide, modifier: Modifier = Modifier, seconds: Float = 3.8f, moving: Boolean = true) {
    val dark = LocalExtras.current.dark
    val context = LocalContext.current.applicationContext
    val painter = remember { DesignPainter(Typefaces.of(context), PhotoShelf(context, { File(it) }, 1)) }
    val moment = rememberInfiniteTransition(label = "guide").animateFloat(0f, 1f, infiniteRepeatable(tween((seconds * 1000).toInt(), easing = LinearEasing)), label = "moment")
    // The box may have any shape. The picture keeps its own, and nothing of it reaches over the edge.
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.aspectRatio(Guide.WIDTH / Guide.HEIGHT).clipToBounds()) {
            val ops = guide.draw(if (moving) moment.value else STILL, dark)
            drawIntoCanvas { painter.draw(it.nativeCanvas, ops, size.width / Guide.WIDTH) }
        }
    }
}

/** One step of a guide: what it looks like, and a few words. */
class Step(val guide: Guide, val text: String)

/** The steps next to each other, each with its number. */
@Composable
fun Steps(steps: List<Step>, modifier: Modifier = Modifier) {
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
        itemsIndexed(steps) { i, step ->
            Column(Modifier.width(196.dp).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    GuideArt(step.guide, Modifier.fillMaxWidth())
                    if (steps.size > 1) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Text(step.text, style = MaterialTheme.typography.bodyMedium, minLines = 2)
            }
        }
    }
}

/** A guide that slides up from below when somebody asks how something works. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideSheet(title: String, steps: List<Step>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Steps(steps)
            BigButton(stringResource(R.string.parts_got), onDismiss, Modifier.fillMaxWidth())
        }
    }
}

private const val STILL = 0.62f
