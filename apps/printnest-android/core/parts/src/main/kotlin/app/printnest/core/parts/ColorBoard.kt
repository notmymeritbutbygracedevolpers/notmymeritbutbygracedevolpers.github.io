package app.printnest.core.parts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.R as Ui

/** The colours that are needed most, and a board to mix any other one. [clear] offers to have no colour at all. */
@Composable
fun ColorStrip(now: Int, modifier: Modifier = Modifier, clear: Boolean = false, onPick: (Int) -> Unit) {
    var mixing by remember { mutableStateOf(false) }
    val name = stringResource(R.string.parts_colour)
    val none = stringResource(R.string.parts_no_colour)
    val own = stringResource(R.string.parts_mix_colour)
    ToolRow(modifier, gap = 10.dp) {
        if (clear) Box(Modifier.size(40.dp).clip(CircleShape).border(if (now == 0) 4.dp else 1.dp, if (now == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape).semantics { contentDescription = none; selected = now == 0 }.clickable(role = Role.Button) { onPick(0) }, contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_close, size = 20.dp) }
        Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.sweepGradient(WHEEL)).semantics { contentDescription = own }.clickable(role = Role.Button) { mixing = true }, contentAlignment = Alignment.Center) { Box(Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_add, size = 16.dp) } }
        // A mixed colour is shown first, so that it can be found again.
        (if (now != 0 && COLORS.none { it.toArgb() == now }) listOf(Color(now)) + COLORS else COLORS).forEach { c ->
            val on = now == c.toArgb()
            Box(Modifier.size(40.dp).clip(CircleShape).background(c).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape).semantics { contentDescription = name; selected = on }.clickable(role = Role.Button) { onPick(c.toArgb()) })
        }
    }
    if (mixing) ColorDialog(if (now == 0) Color.Red.toArgb() else now, { mixing = false }) { mixing = false; onPick(it) }
}

/** Any colour: the strip picks the kind, the field how strong and how light it is. Its number can be typed as well. */
@Composable
fun ColorDialog(start: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var strong by remember { mutableFloatStateOf(first[1]) }
    var bright by remember { mutableFloatStateOf(first[2]) }
    val color = Color.hsv(hue.coerceIn(0f, 360f), strong, bright)
    var typed by remember { mutableStateOf<String?>(null) }
    val code = "%06X".format(color.toArgb() and 0xFFFFFF)
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.parts_mix_colour)) }, confirmButton = { Button({ onPick(color.toArgb()) }) { Text(stringResource(R.string.parts_use)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.parts_cancel)) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val field = stringResource(R.string.parts_how_strong_how_light)
                Canvas(Modifier.fillMaxWidth().height(170.dp).clip(MaterialTheme.shapes.small).follow { x, y -> strong = x; bright = 1 - y; typed = null }, field) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val at = Offset(strong * size.width, (1 - bright) * size.height)
                    drawCircle(Color.White, 11.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                    drawCircle(Color.Black, 13.dp.toPx(), at, style = Stroke(1.dp.toPx()))
                }
                val strip = stringResource(R.string.parts_kind_colour)
                Canvas(Modifier.fillMaxWidth().height(36.dp).clip(CircleShape).follow { x, _ -> hue = x * 360; typed = null }, strip) {
                    drawRect(Brush.horizontalGradient(WHEEL))
                    val at = Offset(hue / 360 * size.width, size.height / 2)
                    drawCircle(Color.White, 13.dp.toPx(), at, style = Stroke(4.dp.toPx()))
                    drawCircle(Color.Black, 15.dp.toPx(), at, style = Stroke(1.dp.toPx()))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.small).background(color).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small))
                    OutlinedTextField(
                        typed ?: code,
                        { v ->
                            val clean = v.filter { it.isDigit() || it.uppercaseChar() in 'A'..'F' }.take(6).uppercase()
                            typed = clean
                            if (clean.length == 6) FloatArray(3).also { android.graphics.Color.colorToHSV(clean.toInt(16) or (0xFF shl 24), it) }.let { hue = it[0]; strong = it[1]; bright = it[2] }
                        },
                        Modifier.weight(1f), label = { Text(stringResource(R.string.parts_number_colour)) }, prefix = { Text("#") }, singleLine = true, shape = MaterialTheme.shapes.medium,
                    )
                }
            }
        },
    )
}

/** Tells where the finger is, in parts of the field, from the first touch until it is lifted. */
private fun Modifier.follow(onAt: (Float, Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        fun at(o: Offset) = onAt((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
        val down = awaitFirstDown()
        at(down.position)
        down.consume()
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            at(change.position)
            change.consume()
        }
    }
}

private val WHEEL = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
private val COLORS = listOf(
    Color.Black, Color.White, Color(0xFF475569), Color(0xFFD4A437), Color(0xFFFFD400), Color(0xFFD32F2F), Color(0xFF7A0A20), Color(0xFFC2185B), Color(0xFF7C3AED), Color(0xFF43105E), Color(0xFF1D4ED8), Color(0xFF081F4A), Color(0xFF00AEEF), Color(0xFF0F766E), Color(0xFF15803D), Color(0xFFEA580C),
    Color(0xFF7B3F00), Color(0xFFFFF4DC), Color(0xFFE8F0FE), Color(0xFFFCE4EC),
)
