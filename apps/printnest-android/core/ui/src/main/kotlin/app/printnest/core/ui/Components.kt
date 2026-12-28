package app.printnest.core.ui

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.printnest.core.model.PrintError
import kotlin.math.roundToInt

@Composable
fun Glyph(@DrawableRes icon: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = androidx.compose.material3.LocalContentColor.current, label: String? = null) {
    Icon(painterResource(icon), contentDescription = label, modifier = modifier.size(size), tint = tint)
}

/** An icon in a round, tinted holder. */
@Composable
fun Badge(@DrawableRes icon: Int, container: Color, content: Color, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.36f)).background(container), contentAlignment = Alignment.Center) {
        Glyph(icon, size = size * 0.52f, tint = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    if (isCramped()) {
        Spacer(Modifier.statusBarsPadding())
        return
    }
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Glyph(R.drawable.ic_arrow_back, label = stringResource(R.string.ui_back)) }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background),
    )
}

/** The way back from a page that is a tab in one of the apps, but not in the other. A tab has none. */
val LocalTabBack: ProvidableCompositionLocal<(() -> Unit)?> = staticCompositionLocalOf { null }

/** The arrow in the title of such a page. A tab shows nothing here. */
@Composable
fun TabArrow() {
    LocalTabBack.current?.let { back -> IconButton(back) { Glyph(R.drawable.ic_arrow_back, label = stringResource(R.string.ui_back)) } }
}

/** The large title of a main screen, with room for a button, so that titles never jump between screens. */
@Composable
fun TabHeader(title: String, action: @Composable () -> Unit = {}) {
    // On a phone that lies on its side the keyboard leaves room for one line. That belongs to the field and to what is found.
    if (isCramped()) return
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        TabArrow()
        Text(title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        action()
    }
}

/** What a coloured tile shows and does. */
class TileSpec(@param:DrawableRes val icon: Int, val title: String, val subtitle: String, val onClick: () -> Unit)

/** Coloured tiles in rows. All tiles of a row have the same height, whatever their text needs. */
@Composable
fun TileGrid(tiles: List<TileSpec>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / 168.dp).toInt().coerceIn(1, 5)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tiles.withIndex().chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (index, tile) -> TileCard(tile, index, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TileCard(tile: TileSpec, index: Int, modifier: Modifier) {
    val (container, content) = LocalExtras.current.tiles.let { it[index % it.size] }
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(container).halftone(lerp(container, content, 0.13f), 11.dp)
            .clickable(role = Role.Button, onClick = tile.onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Badge(tile.icon, content, container, size = 46.dp)
        Column {
            Text(tile.title, style = MaterialTheme.typography.titleLarge, color = content)
            Text(tile.subtitle, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.86f))
        }
    }
}

/** Square buttons with a word below, four or more next to each other, so that everything of every day is one tap away. */
@Composable
fun QuickGrid(tiles: List<TileSpec>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / 104.dp).toInt().coerceIn(4, 8)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.withIndex().chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { (index, tile) -> QuickTile(tile, index, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun QuickTile(tile: TileSpec, index: Int, modifier: Modifier) {
    val (container, content) = LocalExtras.current.tiles.let { it[index % it.size] }
    Column(
        modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = tile.onClick).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(66.dp).clip(RoundedCornerShape(24.dp)).background(container).halftone(lerp(container, content, 0.16f), 9.dp), contentAlignment = Alignment.Center) { Glyph(tile.icon, size = 32.dp, tint = content) }
        Text(tile.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

/** The standard white (or night) card with large round corners. */
@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, container: Color = MaterialTheme.colorScheme.surfaceContainer, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = container, contentColor = androidx.compose.material3.contentColorFor(container).takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onSurface)
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) }
    if (onClick == null) Card(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = colors, content = inner) else Card(onClick, modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, colors = colors, content = inner)
}

/** A row with an icon, two lines of text and something at the end. */
@Composable
fun Line(title: String, modifier: Modifier = Modifier, subtitle: String = "", leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val base = if (onClick != null) modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick) else modifier
    Row(base.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun SwitchLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, subtitle: String = "", enabled: Boolean = true) {
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(checked, enabled, Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).alpha(if (enabled) 1f else DISABLED)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Pill chips for one choice out of several. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Pills(options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String, modifier: Modifier = Modifier, enabled: (T) -> Boolean = { true }) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) Pill(label(option), option == selected, enabled(option)) { onSelect(option) }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, enabled: Boolean = true, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val container by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, label = "pill")
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.clip(CircleShape).background(container).selectable(selected, enabled, Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp).alpha(if (enabled) 1f else DISABLED),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Glyph(icon, size = 20.dp, tint = content)
        Text(text, color = content, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, label: String, modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // Below the smallest number there is nothing left, so the button takes the whole line away where that is possible.
        if (onRemove != null && value == range.first) FilledTonalIconButton(onRemove) { Glyph(R.drawable.ic_delete, size = 20.dp, label = stringResource(R.string.ui_remove_of, label)) } else {
            FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > range.first) { Glyph(R.drawable.ic_remove, label = stringResource(R.string.ui_less_of, label)) }
        }
        Text(value.toString(), Modifier.widthIn(min = 40.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < range.last) { Glyph(R.drawable.ic_add, label = stringResource(R.string.ui_more_of, label)) }
    }
}

/** A slider with buttons for single steps, because a finger is too wide for one millimetre. */
@Composable
fun Dial(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, modifier: Modifier = Modifier, step: Float = 1f, enabled: Boolean = true) {
    Column(modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ onChange((value - step).coerceIn(range)) }, enabled = enabled && value > range.start) { Glyph(R.drawable.ic_remove, label = stringResource(R.string.ui_less_of, title)) }
            Slider(value.coerceIn(range), { onChange((it / step).roundToInt() * step) }, Modifier.weight(1f), enabled = enabled, valueRange = range)
            IconButton({ onChange((value + step).coerceIn(range)) }, enabled = enabled && value < range.endInclusive) { Glyph(R.drawable.ic_add, label = stringResource(R.string.ui_more_of, title)) }
        }
    }
}

/** An icon with its name below it, for rows of tools. */
@Composable
fun ToolButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, selected: Boolean = false) {
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier.clip(MaterialTheme.shapes.medium).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent).clickable(enabled, role = Role.Button, onClick = onClick)
            .widthIn(min = 68.dp).heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 8.dp).alpha(if (enabled) 1f else DISABLED),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Glyph(icon, tint = content)
        Text(label, style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1)
    }
}

/**
 * Tools side by side. Usually a finger pulls the row along. On a phone that lies on its side the tools stand beside the page,
 * where there is room for several rows, so all of them can be seen. [side] is the room to the left and right of them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolRow(modifier: Modifier = Modifier, side: Dp = 0.dp, gap: Dp = 8.dp, align: Alignment.Horizontal = Alignment.Start, content: @Composable () -> Unit) {
    if (isSideways()) {
        FlowRow(modifier.fillMaxWidth().padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(gap, align), verticalArrangement = Arrangement.spacedBy(gap)) { content() }
    } else {
        Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side), Arrangement.spacedBy(gap, align), Alignment.CenterVertically) { content() }
    }
}

/** Hides the clock and the buttons of the phone while [on] is true. A swipe from the edge brings them back for a moment. */
@Composable
fun FullScreen(on: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(on) {
        val bars = WindowCompat.getInsetsController(window, view)
        if (on) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (on) bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** Loading, empty, error and permission screens all share this shape: picture, words, one thing to do. */
@Composable
fun StateView(art: Art, title: String, message: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, second: String? = null, onSecond: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Illustration(art, Modifier.widthIn(max = 260.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = 420.dp))
        if (action != null) Button(onClick = onAction, modifier = Modifier.heightIn(min = 52.dp)) { Text(action) }
        if (second != null) TextButton(onClick = onSecond) { Text(second) }
    }
}

@Composable
fun ErrorView(error: PrintError, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, second: String? = null, onSecond: () -> Unit = {}) =
    StateView(Art.PROBLEM, error.title, "${error.message} ${error.nextStep}", modifier, action, onAction, second, onSecond)

/** How the phone is held, as the first page of the app has measured it. */
val LocalSideways = staticCompositionLocalOf { false }

/** Whether a window of this size is wide, and too low for tools above and below a page. */
fun lowAndWide(width: Dp, height: Dp): Boolean = width > height && height < 520.dp

/** True for a phone that lies on its side. The tools stand beside the page then. */
@Composable
fun isSideways(): Boolean = LocalSideways.current

/** Whether the keyboard covers half of a phone that lies on its side. */
val LocalCramped = staticCompositionLocalOf { false }

/** True when there is only room for what is being typed. Titles and large buttons wait until the keyboard is gone. */
@Composable
fun isCramped(): Boolean = LocalCramped.current

/** The colour beside the page, where Android's buttons and the hole for the camera are while the phone lies on its side. Null is the colour of the app. */
val LocalEdge = staticCompositionLocalOf<MutableState<Color?>> { mutableStateOf(null) }

/** Lets a page that covers the whole screen, like the camera, reach the edge with its own [color]. */
@Composable
fun EdgeColour(color: Color) {
    val edge = LocalEdge.current
    DisposableEffect(edge, color) {
        edge.value = color
        onDispose { if (edge.value == color) edge.value = null }
    }
}

/** One wrong tap must not take away what somebody has made. [what] names it, and [yes] is the button that goes on. */
@Composable
fun AskFirst(question: String, what: String, yes: String, onDismiss: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismiss, title = { Text(question) }, text = if (what.isBlank()) null else ({ Text(what) }), confirmButton = { Button({ onDismiss(); onYes() }) { Text(yes) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.ui_cancel)) } },
)

/** A coloured note inside a page. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int = R.drawable.ic_info, warning: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    val container = if (warning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val content = if (warning) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = container, contentColor = content) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(icon)
            Column {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (action != null) TextButton(onClick = onAction) { Text(action, color = content) }
            }
        }
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null, tonal: Boolean = false) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Glyph(icon)
            Spacer(Modifier.width(10.dp))
        }
        // One word stays in one piece. Only between words a new line may begin. Where the button is too narrow even then, the letters get smaller.
        val words = ' ' in text
        val style = MaterialTheme.typography.titleMedium
        BasicText(
            text, style = style.copy(color = LocalContentColor.current), softWrap = words, maxLines = if (words) 2 else 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        )
    }
    val m = modifier.heightIn(min = 56.dp)
    val inside = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    if (tonal) FilledTonalButton(onClick, m, enabled, contentPadding = inside, content = content) else Button(onClick, m, enabled, contentPadding = inside, content = content)
}

/** A small coloured state label. */
@Composable
fun Tag(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Text(text, modifier.clip(CircleShape).background(container).padding(horizontal = 12.dp, vertical = 5.dp), color = content, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

private const val DISABLED = 0.42f
