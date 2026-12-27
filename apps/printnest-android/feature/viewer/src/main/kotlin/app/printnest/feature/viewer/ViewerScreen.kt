package app.printnest.feature.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.parts.Parcel
import app.printnest.core.parts.SendSheet
import app.printnest.core.policy.Word
import app.printnest.core.ui.ErrorView
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolButton
import app.printnest.core.ui.TopBar
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** Reads a document: scroll, zoom, search, copy text, write on it, sort its pages, send or print it. */
@Composable
fun ViewerScreen(onBack: () -> Unit, onPrint: (String) -> Unit, onOpen: (String) -> Unit, onCover: (String) -> Unit, viewModel: ViewerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var parcel by remember { mutableStateOf<Parcel?>(null) }
    var forms by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val document = state.document
    LaunchedEffect(state.result) { state.result?.let { viewModel.opened(); onOpen(it) } }
    when {
        state.gone -> Scaffold(topBar = { TopBar("", onBack) }) { p -> state.error?.let { ErrorView(it, Modifier.padding(p), stringResource(R.string.viewer_go_back), onBack) } }
        document == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        state.mode == ViewerMode.MARK -> MarkPane(state, viewModel)
        state.mode == ViewerMode.PAGES -> PagesPane(state, viewModel)
        else -> Reader(state, viewModel, onBack, { onPrint(document.id) }, { onCover(document.id) }, { forms = true }) { scope.launch { parcel = Mishaps.guard { viewModel.parcel() } } }
    }
    if (state.busy) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    parcel?.let { SendSheet(it, { parcel = null }, onPrint = { document?.let { d -> onPrint(d.id) } }) }
    if (forms) FormSheet(state.fields, { forms = false }) { values, fixed -> forms = false; viewModel.fill(values, fixed) }
    state.error?.takeIf { !state.gone }?.let { e -> AlertDialog(viewModel::dismiss, confirmButton = { Button(viewModel::dismiss) { Text(stringResource(R.string.viewer_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

@Composable
private fun Reader(state: ViewerState, viewModel: ViewerViewModel, onBack: () -> Unit, onPrint: () -> Unit, onCover: () -> Unit, onForm: () -> Unit, onSend: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val list = rememberLazyListState()
    var searching by rememberSaveable { mutableStateOf(false) }
    val copied = stringResource(R.string.viewer_copied)
    val nothing = stringResource(R.string.viewer_there_no_letters_here)
    val tooLong = stringResource(R.string.viewer_too_long_copy_tap_send)
    fun copy(text: String) {
        val fits = text.length <= MOST_COPIED
        if (text.isNotBlank() && fits) context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("PrintNest", text))
        scope.launch { snackbar.showSnackbar(if (text.isBlank()) nothing else if (fits) copied else tooLong) }
    }
    LaunchedEffect(state.hit, state.hits.isNotEmpty()) { state.hits.getOrNull(state.hit)?.let { list.animateScrollToItem(it.page) } }
    if (searching) BackHandler { searching = false; viewModel.search("") }
    Scaffold(
        topBar = {
            if (searching) SearchBar(state, viewModel) { searching = false; viewModel.search("") } else {
                TopBar(state.document?.title.orEmpty(), onBack) {
                    IconButton({ searching = true }) { Glyph(Ui.drawable.ic_search, label = stringResource(R.string.viewer_search)) }
                    IconButton(onSend) { Glyph(Ui.drawable.ic_share, label = stringResource(R.string.viewer_send_or_save)) }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                if (state.chosen != null) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().horizontalScroll(rememberScrollState()).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(stringResource(R.string.viewer_copy), true, icon = Ui.drawable.ic_content_copy) { copy(viewModel.chosenText()); viewModel.choose(null) }
                        Pill(stringResource(R.string.viewer_whole_page), false, icon = Ui.drawable.ic_select_all) { state.chosen.let { c -> viewModel.choose(TextSpan(c.page, 0, Int.MAX_VALUE - 1)) } }
                        Pill(stringResource(R.string.viewer_cancel), false, icon = Ui.drawable.ic_close) { viewModel.choose(null) }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                        ToolButton(Ui.drawable.ic_print, stringResource(R.string.viewer_print), onPrint)
                        ToolButton(Ui.drawable.ic_draw, stringResource(R.string.viewer_write_sign), { viewModel.setMode(ViewerMode.MARK) })
                        ToolButton(Ui.drawable.ic_content_copy, stringResource(R.string.viewer_copy_all_text), { scope.launch { Mishaps.guard { viewModel.allText() }?.let(::copy) } })
                        ToolButton(Ui.drawable.ic_grid_view, stringResource(R.string.viewer_sort_pages), { viewModel.setMode(ViewerMode.PAGES) })
                        if (state.fields.isNotEmpty()) ToolButton(Ui.drawable.ic_edit_note, stringResource(R.string.viewer_fill), onForm)
                        if (state.policy != null) ToolButton(Ui.drawable.ic_policy, stringResource(R.string.viewer_make_cover), onCover)
                        ToolButton(Ui.drawable.ic_chat, stringResource(R.string.viewer_send), onSend)
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) { padding ->
        var scale by remember { mutableFloatStateOf(1f) }
        val across = rememberScrollState()
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(padding).pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        ) {
            val width = maxWidth
            Box(Modifier.fillMaxSize().horizontalScroll(across, enabled = scale > 1.01f)) {
                LazyColumn(Modifier.width(width * scale), list, contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    items(state.sizes.size) { i -> PageView(state, viewModel, i, scale) { scale = if (scale > 1.05f) 1f else 2.4f } }
                }
            }
            if (state.sizes.isNotEmpty()) {
                Surface(Modifier.align(Alignment.BottomCenter).padding(12.dp), shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.82f)) {
                    val seen by remember { derivedStateOf { list.firstVisibleItemIndex + 1 } }
                    Text(stringResource(R.string.viewer_text, seen, state.sizes.size), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SearchBar(state: ViewerState, viewModel: ViewerViewModel, onClose: () -> Unit) = Surface(color = MaterialTheme.colorScheme.background) {
    Row(Modifier.fillMaxWidth().padding(top = app.printnest.core.parts.statusBarHeight()).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            state.query, viewModel::search, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.viewer_find_document)) }, singleLine = true, shape = MaterialTheme.shapes.large,
            trailingIcon = { if (state.query.isNotBlank()) Text(if (state.hits.isEmpty()) "0" else "${state.hit + 1}/${state.hits.size}") },
        )
        IconButton({ viewModel.nextHit(-1) }) { Glyph(Ui.drawable.ic_arrow_upward, label = stringResource(R.string.viewer_before)) }
        IconButton({ viewModel.nextHit(1) }) { Glyph(Ui.drawable.ic_arrow_downward, label = stringResource(R.string.viewer_next)) }
        IconButton(onClose) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.viewer_close)) }
    }
}

/** One page. A long press picks a word, and pulling on picks everything up to the finger. */
@Composable
private fun PageView(state: ViewerState, viewModel: ViewerViewModel, index: Int, scale: Float, onDouble: () -> Unit) {
    val size = state.sizes[index]
    val scope = rememberCoroutineScope()
    val base = with(LocalDensity.current) { 420.dp.toPx() }.roundToInt().coerceAtMost(1300)
    val sharp = if (scale > 2.6f) 3 else if (scale > 1.3f) 2 else 1
    val image by produceState<Bitmap?>(null, index, sharp) { viewModel.page(index, base * sharp)?.let { value = it } }
    val words = remember(state.texts[index]) { state.texts[index]?.lines.orEmpty().flatMap { it.words } }
    val now by rememberUpdatedState(words)
    val double by rememberUpdatedState(onDouble)
    fun nearest(x: Float, y: Float): Int = now.indices.minByOrNull { i -> now[i].let { w -> hypot((x - x.coerceIn(w.left, w.right)), (y - y.coerceIn(w.top, w.bottom)) * 2.5f) } } ?: -1
    val touch = Modifier.pointerInput(index) { detectTapGestures(onDoubleTap = { double() }, onTap = { viewModel.choose(null) }) }.pointerInput(index) {
        var from = -1
        detectDragGesturesAfterLongPress(onDragStart = { at ->
            val x = at.x / this.size.width * size.width
            val y = at.y / this.size.height * size.height
            scope.launch {
                viewModel.text(index, look = true)
                from = nearest(x, y)
                if (from >= 0) viewModel.choose(TextSpan(index, from, from))
            }
        }) { change, _ ->
            change.consume()
            val to = nearest(change.position.x / this.size.width * size.width, change.position.y / this.size.height * size.height)
            if (from >= 0 && to >= 0) viewModel.choose(TextSpan(index, from, to))
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(size.width / size.height).shadow(3.dp).background(Color.White).then(touch), contentAlignment = Alignment.Center) {
        image?.let { Image(it.asImageBitmap(), stringResource(R.string.viewer_page, index + 1), Modifier.fillMaxSize()) } ?: CircularProgressIndicator()
        Canvas(Modifier.fillMaxSize()) {
            val f = this.size.width / size.width
            fun mark(w: Word, color: Color) = drawRect(color, Offset(w.left * f - 2, w.top * f - 1), Size((w.right - w.left) * f + 4, (w.bottom - w.top) * f + 2))
            state.hits.forEachIndexed { n, h -> if (h.page == index) h.range.forEach { i -> words.getOrNull(i)?.let { mark(it, if (n == state.hit) Inks.Magenta.copy(alpha = 0.45f) else Inks.Yellow.copy(alpha = 0.5f)) } } }
            state.chosen?.takeIf { it.page == index }?.let { c -> words.forEachIndexed { i, w -> if (i in c.range) mark(w, Inks.Cyan.copy(alpha = 0.38f)) } }
        }
    }
}

/** Android closes an app that hands more than about a million bytes to the clipboard. */
private const val MOST_COPIED = 200_000
