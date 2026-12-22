package app.printnest.feature.preview

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.model.SheetSide
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.ErrorView
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Note
import app.printnest.core.ui.TopBar
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PreviewScreen(onBack: () -> Unit, onAddPrinter: () -> Unit, onSent: (Long) -> Unit, viewModel: PreviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(viewModel::savePdf) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.print() }
    val fileName = state.document?.title?.substringBeforeLast('.').orEmpty().ifBlank { "document" } + ".pdf"
    val savedText = stringResource(R.string.preview_saved_as_pdf)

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
    Scaffold(
        topBar = { TopBar(state.document?.title ?: stringResource(R.string.preview_preview), onBack) { if (state.document != null) MoreMenu(saveAs, share) { viewModel.systemPrint(context) } } },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (state.document != null) PrintBar(state, onAddPrinter, saveAs, ::printNow) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val document = state.document
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(72.dp)) }
            document == null -> state.error?.let { ErrorView(it, Modifier.padding(padding), stringResource(R.string.preview_go_back), onBack) }
            else -> BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val pager = rememberPagerState { state.sides.size }
                val settings: @Composable (Modifier) -> Unit = { m ->
                    Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (document.notices.isNotEmpty()) Note(stringResource(R.string.preview_layout_may_differ_from_original) + " " + document.notices.joinToString(". ") { it.label } + ".", warning = true, icon = Ui.drawable.ic_info)
                        SettingsPanel(state, viewModel, onAddPrinter, saveAs) { viewModel.systemPrint(context) }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                val pagesHeight = (maxHeight * 0.5f).coerceIn(220.dp, 520.dp)
                if (maxWidth >= 720.dp) {
                    Row(Modifier.fillMaxSize()) {
                        Pages(state, viewModel, pager, Modifier.weight(1.15f).fillMaxHeight())
                        settings(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Pages(state, viewModel, pager, Modifier.fillMaxWidth().height(pagesHeight))
                        settings(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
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
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                val sheets = state.sheetCount * state.settings.copies
                Text(if (sheets == 1) stringResource(R.string.preview_1_sheet) else stringResource(R.string.preview_sheets, sheets), style = MaterialTheme.typography.titleMedium)
                Text(state.printer?.displayName ?: stringResource(R.string.preview_no_printer_yet), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            when {
                state.busy -> CircularProgressIndicator()
                state.printer == null -> {
                    BigButton(stringResource(R.string.preview_save_pdf), onSave, tonal = true)
                    BigButton(stringResource(R.string.preview_add_printer), onAddPrinter)
                }
                else -> BigButton(stringResource(R.string.preview_print), onPrint, icon = Ui.drawable.ic_print_fill, enabled = state.canPrint && state.rangeError == null)
            }
        }
    }
}

@Composable
private fun Pages(state: PreviewState, viewModel: PreviewViewModel, pager: PagerState, modifier: Modifier) {
    var zoomed by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    Column(modifier) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), pageSpacing = 8.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp), key = { it }) { index ->
            val side = state.sides.getOrNull(index)
            if (side != null) {
                Box(Modifier.fillMaxSize().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    PageImage(state, viewModel, index, side, Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.preview_zoom)) { zoomed = index }, 900)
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
    zoomed?.let { index -> state.sides.getOrNull(index)?.let { ZoomDialog(state, viewModel, index, it) { zoomed = null } } }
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
        } else if (elevated) {
            CircularProgressIndicator(Modifier.size(36.dp))
        }
    }
}

@Composable
private fun ZoomDialog(state: PreviewState, viewModel: PreviewViewModel, index: Int, side: SheetSide, onDismiss: () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transform = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
            offset = if (scale == 1f) Offset.Zero else offset + pan
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.inverseSurface) {
            Box(
                Modifier.fillMaxSize().transformable(transform).pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2.5f
                        offset = Offset.Zero
                    })
                },
                contentAlignment = Alignment.Center,
            ) {
                val px = with(LocalDensity.current) { 1000.dp.toPx() }.toInt().coerceAtMost(2000)
                Box(Modifier.fillMaxSize().padding(12.dp).graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y), contentAlignment = Alignment.Center) {
                    PageImage(state, viewModel, index, side, Modifier, px, elevated = false)
                }
                IconButton(onDismiss, Modifier.align(Alignment.TopEnd).padding(20.dp).background(MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.CircleShape)) {
                    Glyph(Ui.drawable.ic_close, label = stringResource(R.string.preview_close), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

private const val MAX_ZOOM = 6f
