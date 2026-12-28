package app.printnest.feature.cover

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.printnest.core.parts.ZoomBox
import app.printnest.core.parts.rememberZoom
import app.printnest.core.policy.Lessons
import app.printnest.core.policy.PageText
import app.printnest.core.policy.Taught
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Note
import app.printnest.core.ui.Pill
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import java.io.IOException
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

/** The policy as a paper: its pages for the eyes, and its words for the fingers. */
class Paper(val pages: PdfPages, val texts: List<PageText>)

/**
 * Insurers change their papers from time to time. Here the user taps on the amount or the name once, and from then on the
 * app finds it at the same place on every policy of this insurer.
 */
@Composable
internal fun TeachScreen(viewModel: CoverViewModel, onDismiss: () -> Unit) {
    val paper by produceState<Paper?>(null) { value = viewModel.paper() ?: run { onDismiss(); null } }
    DisposableEffect(paper) { onDispose { paper?.pages?.close() } }
    var page by remember { mutableIntStateOf(0) }
    var field by remember { mutableStateOf(Taught.AMOUNT) }
    var picked by remember { mutableStateOf(emptySet<Int>()) }
    var said by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(page, field) { picked = emptySet() }
    BackHandler(onBack = onDismiss)
    val now = paper
    val words = remember(now, page) { now?.texts?.getOrNull(page)?.lines.orEmpty().flatMap { it.words } }
    val text = picked.sorted().mapNotNull { words.getOrNull(it)?.text }.joinToString(" ")
    val fits = picked.isNotEmpty() && Lessons.good(field, text)
    val learned = stringResource(R.string.cover_learned_next_policy_insurer_read)
    val wrong = stringResource(R.string.cover_these_words_do_not_fit)
    val tools: @Composable (Modifier) -> Unit = { m ->
        Surface(m, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
            Column(Modifier.navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.cover_what_do_want_show), style = MaterialTheme.typography.titleSmall)
                ToolRow { Taught.entries.forEach { t -> Pill(t.label, field == t) { field = t; said = "" } } }
                Text(if (text.isEmpty()) stringResource(R.string.cover_now_tap_paper_several_words) else text, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (picked.isNotEmpty() && !fits) Text(wrong, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                if (said.isNotEmpty()) Note(said, icon = Ui.drawable.ic_check_circle)
                BigButton(stringResource(R.string.cover_remember_place), { scope.launch { if (viewModel.teach(page, picked, field)) { said = learned; picked = emptySet() } } }, Modifier.fillMaxWidth(), enabled = fits, icon = Ui.drawable.ic_school)
            }
        }
    }
    val sheet: @Composable (Modifier) -> Unit = { m ->
        if (now == null) Box(m, contentAlignment = Alignment.Center) { CircularProgressIndicator() } else SheetOfPaper(now, page, picked, m) { said = ""; picked = it }
    }
    val low = isSideways()
    Scaffold(
        topBar = {
            TopBar(stringResource(R.string.cover_show_where_stands), onDismiss) {
                val last = (now?.texts?.size ?: 1) - 1
                if (last > 0) {
                    IconButton({ page-- }, enabled = page > 0) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.cover_page_before)) }
                    Text("${page + 1} / ${last + 1}", style = MaterialTheme.typography.labelLarge)
                    IconButton({ page++ }, enabled = page < last) { Glyph(Ui.drawable.ic_arrow_forward, label = stringResource(R.string.cover_next_page)) }
                }
            }
        },
        bottomBar = { if (!low) tools(Modifier.fillMaxWidth()) }, containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) { padding ->
        if (low) Row(Modifier.fillMaxSize().padding(padding)) {
            sheet(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { tools(Modifier.fillMaxWidth()) }
        } else sheet(Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
private fun SheetOfPaper(paper: Paper, page: Int, picked: Set<Int>, modifier: Modifier, onPick: (Set<Int>) -> Unit) {
    val size = paper.pages.sizes.getOrNull(page) ?: return
    val words = remember(paper, page) { paper.texts.getOrNull(page)?.lines.orEmpty().flatMap { it.words } }
    val zoom = rememberZoom(6f)
    LaunchedEffect(page) { zoom.fit() }
    val image by produceState<Bitmap?>(null, paper, page) {
        value = withContext(Dispatchers.IO) {
            try {
                SheetRenderer.preview(paper.pages, PdfOutput.wholePage(page, size), WIDTH, PreviewLook.Color)
            } catch (_: IOException) {
                // The page was closed while it was being drawn.
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        }
    }
    // A finger is wider than a line, so the nearest word is meant.
    fun nearest(x: Float, y: Float): Int = words.indices.minByOrNull { i -> words[i].let { w -> hypot(x - x.coerceIn(w.left, w.right), (y - y.coerceIn(w.top, w.bottom)) * 2f) } } ?: -1
    val touch = Modifier.pointerInput(paper, page, picked) {
        detectTapGestures(onDoubleTap = { zoom.fit() }) { at ->
            val i = nearest(at.x / this.size.width * size.width, at.y / this.size.height * size.height)
            if (i >= 0) onPick(if (i in picked) picked - i else picked + i)
        }
    }.pointerInput(paper, page) {
        var from = -1
        detectDragGesturesAfterLongPress(onDragStart = { at -> from = nearest(at.x / this.size.width * size.width, at.y / this.size.height * size.height); if (from >= 0) onPick(setOf(from)) }) { change, _ ->
            change.consume()
            val to = nearest(change.position.x / this.size.width * size.width, change.position.y / this.size.height * size.height)
            if (from >= 0 && to >= 0) onPick((minOf(from, to)..maxOf(from, to)).toSet())
        }
    }
    ZoomBox(zoom, modifier) {
        Box(Modifier.padding(12.dp).aspectRatio(size.width / size.height).shadow(6.dp).background(Color.White).then(touch), contentAlignment = Alignment.Center) {
            image?.let { Image(it.asImageBitmap(), stringResource(R.string.cover_page, page + 1), Modifier.fillMaxSize()) } ?: CircularProgressIndicator()
            Canvas(Modifier.fillMaxSize()) {
                val f = this.size.width / size.width
                words.forEachIndexed { i, w -> drawRect(if (i in picked) Inks.Magenta.copy(alpha = 0.4f) else Inks.Cyan.copy(alpha = 0.13f), Offset(w.left * f - 2, w.top * f - 1), Size((w.right - w.left) * f + 4, (w.bottom - w.top) * f + 2)) }
            }
        }
    }
}

private const val WIDTH = 1500
