package app.printnest.feature.campus

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.hub.CampusJob
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.Tag
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.rememberPermit
import kotlinx.coroutines.delay
import app.printnest.core.ui.R as Ui

/** The steps that an order goes through at the desk. */
internal enum class CampusStep(val key: String) { WAITING("pending"), PRINTING("printing"), READY("finished"), DONE("collected") }

/** The print desk of Campus Print on the phone: the orders of the students, printed in the way that they have asked for. */
@Composable
fun CampusScreen(onBack: () -> Unit, onPrint: (List<String>) -> Unit, viewModel: CampusViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    var leaving by remember { mutableStateOf(false) }
    // While the page is open it asks every few seconds, as the page on the computer does.
    LaunchedEffect(state.signedIn, owner) {
        if (state.signedIn == true) owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh(quiet = true)
                delay(EVERY_MS)
            }
        }
    }
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.opened(); onPrint(it) } }
    Scaffold(
        topBar = {
            TopBar("Campus Print", onBack) {
                if (state.signedIn == true) {
                    IconButton({ viewModel.refresh(quiet = false) }) { Glyph(Ui.drawable.ic_refresh, label = stringResource(R.string.campus_look_again)) }
                    IconButton({ leaving = true }) { Glyph(Ui.drawable.ic_lock, label = stringResource(R.string.campus_sign_out)) }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when (state.signedIn) {
            null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            false -> Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { SignIn(state, viewModel) }
            true -> Orders(state, viewModel, Modifier.padding(padding))
        }
    }
    if (leaving) AskFirst(stringResource(R.string.campus_sign_out_print_desk), stringResource(R.string.campus_password_forgotten_phone_orders_stay), stringResource(R.string.campus_sign_out), { leaving = false }) { leaving = false; viewModel.leave() }
}

@Composable
private fun ColumnScope.SignIn(state: CampusState, viewModel: CampusViewModel) {
    var page by rememberSaveable(state.page) { mutableStateOf(state.page) }
    var pin by rememberSaveable { mutableStateOf("") }
    GuideArt(Guide.DESK, Modifier.fillMaxWidth().heightIn(max = 240.dp).align(Alignment.CenterHorizontally))
    Text(stringResource(R.string.campus_orders_print_desk_right_beside), style = MaterialTheme.typography.bodyLarge)
    state.error?.let { Note(it, warning = true) }
    OutlinedTextField(page, { page = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.campus_page_print_desk)) }, singleLine = true, shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    OutlinedTextField(pin, { pin = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.campus_password_desk)) }, singleLine = true, shape = MaterialTheme.shapes.large, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else BigButton(stringResource(R.string.campus_sign), { viewModel.connect(page, pin) }, Modifier.fillMaxWidth(), enabled = page.isNotBlank() && pin.isNotBlank(), icon = Ui.drawable.ic_login)
}

@Composable
private fun nameOf(step: CampusStep): String = when (step) {
    CampusStep.WAITING -> stringResource(R.string.campus_waiting)
    CampusStep.PRINTING -> stringResource(R.string.campus_printing)
    CampusStep.READY -> stringResource(R.string.campus_ready)
    CampusStep.DONE -> stringResource(R.string.campus_collected)
}

@Composable
private fun Orders(state: CampusState, viewModel: CampusViewModel, modifier: Modifier) {
    var step by rememberSaveable { mutableStateOf(CampusStep.WAITING) }
    val notify = rememberPermit(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()) { if (it) viewModel.setWatch(true) }
    val shown = state.jobs.filter { it.status == step.key }.let { l -> if (step == CampusStep.WAITING) l.sortedBy { it.created } else l.sortedByDescending { it.created } }
    LazyVerticalGrid(
        GridCells.Adaptive(320.dp), modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.error?.let { Note(it, warning = true) }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                ToolRow { CampusStep.entries.forEach { s -> val n = state.jobs.count { it.status == s.key }; Pill(nameOf(s) + if (n == 0) "" else "  $n", step == s) { step = s } } }
                SwitchLine(stringResource(R.string.campus_tell_me_about_new_orders), state.watch, { on -> if (on && !notify.granted) notify.ask() else viewModel.setWatch(on) }, subtitle = stringResource(R.string.campus_also_when_app_closed_android))
            }
        }
        if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GuideArt(Guide.DESK, Modifier.fillMaxWidth().heightIn(max = 180.dp))
                Text(stringResource(R.string.campus_nothing_here_at_moment), style = MaterialTheme.typography.titleMedium)
            }
        }
        items(shown, key = { it.id }) { Order(it, step, state.busy, viewModel) }
    }
}

@Composable
private fun Order(job: CampusJob, step: CampusStep, busy: Boolean, viewModel: CampusViewModel) = Panel(padding = 14.dp) {
    val context = LocalContext.current
    val tiles = LocalExtras.current.tiles
    val (container, content) = tiles[step.ordinal % tiles.size]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(62.dp).clip(RoundedCornerShape(18.dp)).background(container), contentAlignment = Alignment.Center) { Text(job.token.ifBlank { job.code }, color = content, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1) }
        Column(Modifier.weight(1f)) {
            Text(job.name.ifBlank { if (job.walkIn) stringResource(R.string.campus_at_counter) else stringResource(R.string.campus_order, job.code) }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(DateUtils.getRelativeTimeSpanString(job.created * 1000).toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (job.price > 0) Tag("\u20b9${"%.0f".format(job.price)}" + if (job.paid) " \u2713" else "", if (job.paid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer, if (job.paid) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer)
    }
    ToolRow {
        Tag(if (job.color) stringResource(R.string.campus_colour) else stringResource(R.string.campus_black_white), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        Tag(if (job.copies == 1) stringResource(R.string.campus_1_copy) else stringResource(R.string.campus_copies, job.copies), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        Tag(if (job.twoSided) stringResource(R.string.campus_both_sides) else stringResource(R.string.campus_one_side), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        Tag(job.paper, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    }
    job.files.forEach { f ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glyph(Ui.drawable.ic_description, size = 20.dp)
            Text(f.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (f.pages > 0) stringResource(R.string.campus_p, f.pages) else Formatter.formatShortFileSize(context, f.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (job.note.isNotBlank()) Note(job.note, icon = Ui.drawable.ic_edit_note)
    ToolRow {
        if (job.files.isNotEmpty()) Pill(if (step == CampusStep.WAITING) stringResource(R.string.campus_print) else stringResource(R.string.campus_print_again), step == CampusStep.WAITING, enabled = !busy, icon = Ui.drawable.ic_print) { viewModel.print(job) }
        when (step) {
            CampusStep.WAITING, CampusStep.PRINTING -> Pill(stringResource(R.string.campus_ready_2), false, enabled = !busy, icon = Ui.drawable.ic_check) { viewModel.mark(job, CampusStep.READY) }
            CampusStep.READY -> Pill(stringResource(R.string.campus_handed_over), false, enabled = !busy, icon = Ui.drawable.ic_task_alt) { viewModel.mark(job, CampusStep.DONE) }
            CampusStep.DONE -> Unit
        }
        if (!job.paid && job.price > 0) {
            Pill(stringResource(R.string.campus_paid_cash), false, enabled = !busy, icon = Ui.drawable.ic_payments) { viewModel.paid(job, "cash") }
            Pill(stringResource(R.string.campus_paid_by_upi), false, enabled = !busy, icon = Ui.drawable.ic_qr_code_2) { viewModel.paid(job, "upi") }
        }
    }
}

private const val EVERY_MS = 6_000L
