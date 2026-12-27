package app.printnest.core.parts

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntSize

/** How closely something is looked at, and which part of it. */
@Stable
class ZoomState(private val most: Float) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    val zoomed: Boolean get() = scale > 1.01f

    fun fit() {
        scale = 1f
        offset = Offset.Zero
    }

    /** Zooms around [centre], a place in a box of the size [room]. */
    fun by(factor: Float, pan: Offset, centre: Offset, room: IntSize) {
        val next = (scale * factor).coerceIn(1f, most)
        val middle = Offset(room.width / 2f, room.height / 2f)
        val moved = (offset - (centre - middle)) * (next / scale) + (centre - middle) + pan
        scale = next
        val far = Offset(room.width * (next - 1) / 2 + room.width * 0.1f * (next - 1).coerceAtMost(1f), room.height * (next - 1) / 2 + room.height * 0.1f * (next - 1).coerceAtMost(1f))
        offset = if (next <= 1f) Offset.Zero else Offset(moved.x.coerceIn(-far.x, far.x), moved.y.coerceIn(-far.y, far.y))
    }
}

/** Begins anew when the phone is turned, because everything has another place on the screen then. */
@Composable
fun rememberZoom(most: Float = 8f): ZoomState = remember(LocalConfiguration.current.orientation) { ZoomState(most) }

/**
 * Lets two fingers zoom and move the content. While it is zoomed in, one finger moves it too, unless [oneFinger] is off
 * because one finger draws. Tapping twice goes closer and back.
 */
@Composable
fun ZoomBox(state: ZoomState, modifier: Modifier = Modifier, oneFinger: Boolean = true, onTap: ((Offset) -> Unit)? = null, content: @Composable BoxScope.() -> Unit) {
    val single by rememberUpdatedState(oneFinger)
    val tap by rememberUpdatedState(onTap)
    Box(
        modifier.clipToBounds()
            .pointerInput(state) { detectTapGestures(onDoubleTap = { at -> if (state.zoomed) state.fit() else state.by(CLOSER, Offset.Zero, at, size) }, onTap = { tap?.invoke(it) }) }
            .pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        // What is inside may need two fingers for itself, for example to fit a photo into its frame.
                        if ((fingers > 1 || single && state.zoomed) && event.changes.none { it.isConsumed }) {
                            state.by(event.calculateZoom(), event.calculatePan(), event.calculateCentroid().takeIf { it != Offset.Unspecified } ?: Offset(size.width / 2f, size.height / 2f), size)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = state.scale; scaleY = state.scale; translationX = state.offset.x; translationY = state.offset.y }, contentAlignment = Alignment.Center, content = content)
    }
}

private const val CLOSER = 2.6f

/** Room for the clock, for bars that are not the usual title bar. */
@Composable
fun statusBarHeight(): androidx.compose.ui.unit.Dp = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
