package app.printnest.feature.preview

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.model.POINTS_PER_MM
import app.printnest.core.model.SheetSide
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.ErrorView
import app.printnest.core.ui.FullScreen
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.TopBar
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PreviewScreen(onBack: () -> Unit, onAddPrinter: () -> Unit, onSent: (Long) -> Unit, onPhotos: () -> Unit, viewModel: PreviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(viewModel::savePdf) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.print() }
    val fileName = state.document?.title?.substringBeforeLast('.').orEmpty().ifBlank { "document" } + ".pdf"
    val savedText = stringResource(R.string.preview_saved_as_pdf)
    val pager = rememberPagerState { state.sides.size }
    var full by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.sentJob) {
        state.sentJob?.let {
            viewModel.messageShown()
            onSent(it)
        }
    }
    LaunchedEffect(state.savedPdf) {
        if (state.savedPdf) {
            viewModel.messageShown()
            snackbar.showSnackbar(savedText)
        }
    }
    val problem = state.error?.takeIf { state.document != null }
    LaunchedEffect(problem) {
        if (problem != null) {
            snackbar.showSnackbar("${problem.message} ${problem.nextStep}")
            viewModel.messageShown()
        }
    }

    fun printNow() {
        // The progress message is helpful but optional, so printing goes on whatever the answer is.
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.print()
        }
    }

    val share: () -> Unit = { scope.launch { viewModel.shareIntent()?.let(context::startActivity) } }
    val saveAs: () -> Unit = { save.launch(fileName) }
    if (full && state.sides.isNotEmpty()) {
        FullPreview(state, viewModel, pager, ::printNow) { full = false }
        return
    }
    Scaffold(
        topBar = {
            TopBar(state.document?.title ?: stringResource(R.string.preview_preview), onBack) {
                if (state.document != null) {
                    IconButton({ full = true }) { Glyph(Ui.drawable.ic_fullscreen, label = stringResource(R.string.preview_full_screen)) }
                    MoreMenu(saveAs, share) { viewModel.systemPrint(context) }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (state.document != null) PrintBar(state, onAddPrinter, saveAs, ::printNow) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val document = state.document
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
            document == null -> state.error?.let { ErrorView(it, Modifier.padding(padding), stringResource(R.string.preview_go_back), onBack) }
            else -> BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val settings: @Composable (Modifier) -> Unit = { m ->
                    Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (document.notices.isNotEmpty()) Note(stringResource(R.string.preview_layout_may_differ_from_original) + " " + document.notices.joinToString(". ") { it.label } + ".", warning = true, icon = Ui.drawable.ic_info)
                        if (state.photoCount > 0) EditPhotos { viewModel.passPhotos(); onPhotos() }
                        SettingsPanel(state, viewModel, onAddPrinter, saveAs) { viewModel.systemPrint(context) }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                val pagesHeight = (maxHeight * 0.5f).coerceIn(220.dp, 520.dp)
                if (maxWidth >= 720.dp) {
                    Row(Modifier.fillMaxSize()) {
                        Pages(state, viewModel, pager, Modifier.weight(1.15f).fillMaxHeight()) { full = true }
                        settings(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Pages(state, viewModel, pager, Modifier.fillMaxWidth().height(pagesHeight)) { full = true }
                        settings(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPhotos(onClick: () -> Unit) = Panel(onClick = onClick, padding = 12.dp) {
    Line(
        stringResource(R.string.preview_edit_photos), subtitle = stringResource(R.string.preview_crop_turn_change_colours_or), leading = { Badge(Ui.drawable.ic_auto_awesome_mosaic, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) },
        trailing = { Glyph(Ui.drawable.ic_chevron_right) },
    )
}

@Composable
private fun MoreMenu(onSave: () -> Unit, onShare: () -> Unit, onSystem: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Glyph(Ui.drawable.ic_more_vert, label = stringResource(R.string.preview_more)) }
    DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium) {
        DropdownMenuItem({ Text(stringResource(R.string.preview_save_as_pdf)) }, { open = false; onSave() }, leadingIcon = { Glyph(Ui.drawable.ic_save) })
        DropdownMenuItem({ Text(stringResource(R.string.preview_share)) }, { open = false; onShare() }, leadingIcon = { Glyph(Ui.drawable.ic_share) })
        DropdownMenuItem({ Text(stringResource(R.string.preview_android_print_dialog)) }, { open = false; onSystem() }, leadingIcon = { Glyph(Ui.drawable.ic_open_in_new) })
    }
}

@Composable
private fun PrintBar(state: PreviewState, onAddPrinter: () -> Unit, onSave: () -> Unit, onPrint: () -> Unit) {
    val sheets = state.sheetCount * state.settings.copies
    val count = if (sheets == 1) stringResource(R.string.preview_1_sheet) else stringResource(R.string.preview_sheets, sheets)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.printer == null && !state.busy) {
                // Two buttons need the whole width of a small phone.
                Text("$count \u00b7 " + stringResource(R.string.preview_no_printer_yet), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(stringResource(R.string.preview_save_pdf), onSave, Modifier.weight(1f), tonal = true)
                    BigButton(stringResource(R.string.preview_add_printer), onAddPrinter, Modifier.weight(1f))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(count, style = MaterialTheme.typography.titleMedium)
                        Text(state.printer?.displayName.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    if (state.busy) CircularProgressIndicator() else BigButton(stringResource(R.string.preview_print), onPrint, icon = Ui.drawable.ic_print_fill, enabled = state.canPrint && state.rangeError == null)
                }
            }
        }
    }
}

@Composable
private fun Pages(state: PreviewState, viewModel: PreviewViewModel, pager: PagerState, modifier: Modifier, onFull: () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(modifier) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 8.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp), key = { it }) { index ->
            val side = state.sides.getOrNull(index)
            if (side != null) {
                Box(Modifier.fillMaxSize().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    PageImage(state, viewModel, index, side, Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.preview_full_screen), onClick = onFull), 900)
                }
            }
        }
        if (state.sides.isNotEmpty()) {
            Text(
                stringResource(R.string.preview_text, min(pager.currentPage + 1, state.sides.size), state.sides.size), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.sides.size > 1) Thumbnails(state, viewModel, pager.currentPage) { scope.launch { pager.animateScrollToPage(it) } }
    }
}

@Composable
private fun Thumbnails(state: PreviewState, viewModel: PreviewViewModel, current: Int, onPick: (Int) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(current) { list.animateScrollToItem((current - 2).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().height(74.dp), list, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        itemsIndexed(state.sides) { index, side ->
            val shape = RoundedCornerShape(6.dp)
            PageImage(
                state, viewModel, index, side,
                Modifier.fillMaxHeight().border(if (index == current) 3.dp else 1.dp, if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape).clip(shape)
                    .clickable(role = Role.Button) { onPick(index) },
                160, elevated = false,
            )
        }
    }
}

@Composable
private fun PageImage(state: PreviewState, viewModel: PreviewViewModel, index: Int, side: SheetSide, modifier: Modifier, widthPx: Int, elevated: Boolean = true) {
    // Long receipts are drawn narrower so that they never need a huge bitmap.
    val tall = side.size.height / side.size.width
    val width = if (tall > 3) (widthPx * 3 / tall).roundToInt().coerceAtLeast(120) else widthPx
    val image by produceState<Bitmap?>(null, side, state.settings.color, state.settings.dither, state.settings.threshold, state.printer?.id, width) { value = viewModel.render(index, width) }
    val shape = RoundedCornerShape(if (elevated) 8.dp else 6.dp)
    Box((if (elevated) Modifier.shadow(8.dp, shape) else Modifier).aspectRatio(side.size.width / side.size.height, matchHeightConstraintsFirst = tall > 1).then(modifier).background(Color.White, shape), contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(shown.asImageBitmap(), stringResource(R.string.preview_page, index + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (elevated && !state.settings.borderless && state.options.edgeMm > 0) Reach(state.options.edgeMm, side)
        } else if (elevated) {
            CircularProgressIndicator(Modifier.size(36.dp))
        }
    }
}

/** The dashed line shows how far the printer reaches. Nothing outside it is printed. */
@Composable
private fun Reach(edgeMm: Float, side: SheetSide) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    Canvas(Modifier.fillMaxSize()) {
        val inset = edgeMm * POINTS_PER_MM * size.width / side.size.width
        drawRect(color, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f))))
    }
}

/** The pages on the whole screen. Swipe to turn a page, pinch or tap twice to look closer. */
@Composable
private fun FullPreview(state: PreviewState, viewModel: PreviewViewModel, pager: PagerState, onPrint: () -> Unit, onClose: () -> Unit) {
    var zoomed by remember { mutableStateOf(false) }
    FullScreen(true)
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Box {
            HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, userScrollEnabled = !zoomed, key = { it }) { index ->
                state.sides.getOrNull(index)?.let { ZoomPage(state, viewModel, index, it, pager.currentPage == index) { zoomed = it } }
            }
            Row(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                    Text(stringResource(R.string.preview_text, min(pager.currentPage + 1, state.sides.size), state.sides.size), Modifier.padding(horizontal = 18.dp, vertical = 14.dp), style = MaterialTheme.typography.labelLarge)
                }
                if (state.printer != null) BigButton(stringResource(R.string.preview_print), onPrint, icon = Ui.drawable.ic_print_fill, enabled = state.canPrint && state.rangeError == null)
            }
            Surface(onClose, Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(12.dp).size(48.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                Box(contentAlignment = Alignment.Center) { Glyph(Ui.drawable.ic_fullscreen_exit, label = stringResource(R.string.preview_leave_full_screen)) }
            }
        }
    }
}

@Composable
private fun ZoomPage(state: PreviewState, viewModel: PreviewViewModel, index: Int, side: SheetSide, current: Boolean, onZoomed: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    fun fit() {
        scale = 1f
        offset = Offset.Zero
        onZoomed(false)
    }
    // A page that is left goes back to its full size.
    LaunchedEffect(current) { if (!current) { scale = 1f; offset = Offset.Zero } }
    val px = with(LocalDensity.current) { 1000.dp.toPx() }.toInt().coerceAtMost(2000)
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onDoubleTap = {
                if (scale > 1f) fit() else {
                    scale = 2.5f
                    onZoomed(true)
                }
            })
        }.pointerInput(Unit) {
            // One finger turns the page while the whole page is shown, so only two fingers are taken then.
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    val two = event.changes.count { it.pressed } > 1
                    if (two || scale > 1f) {
                        scale = (scale * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                        offset = if (scale == 1f) Offset.Zero else offset + event.calculatePan()
                        onZoomed(scale > 1f)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().padding(12.dp).graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y), contentAlignment = Alignment.Center) {
            PageImage(state, viewModel, index, side, Modifier, px)
        }
    }
}

private const val MAX_ZOOM = 6f
