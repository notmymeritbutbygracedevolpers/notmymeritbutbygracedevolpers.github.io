package app.printnest.feature.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.design.Guide
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.PeopleSheet
import app.printnest.core.policy.AgentSeal
import app.printnest.core.policy.AmountStyle
import app.printnest.core.policy.CoverAlign
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.PinDirectory
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Dial
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolRow
import app.printnest.render.cover.CoverDesk
import app.printnest.render.cover.KeptCover
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone
import java.util.UUID
import app.printnest.core.ui.R as Ui

@Composable
internal fun ColumnScope.Details(state: CoverState, desk: CoverDesk?, viewModel: CoverViewModel, onTeach: () -> Unit, onOpen: () -> Unit) {
    var people by remember { mutableStateOf(false) }
    var places by remember { mutableStateOf(false) }
    var dates by remember { mutableStateOf(false) }
    Panel(onClick = onOpen, padding = 12.dp, container = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GuideArt(Guide.POLICY, Modifier.size(120.dp, 75.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cover_fill_from_policy_pdf), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.cover_everything_read_by_itself), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    state.policy?.let { p ->
        val checked = if (p.amountChecked) stringResource(R.string.cover_amount_was_checked_against_words) else ""
        Note(listOf(p.insurer, checked).filter { it.isNotBlank() }.joinToString(". "), icon = Ui.drawable.ic_check_circle)
        if (p.mobileHidden || p.mobile.isBlank()) Note(stringResource(R.string.cover_insurer_hides_phone_number_pick), icon = Ui.drawable.ic_person_search, action = stringResource(R.string.cover_contacts), onAction = { people = true })
    }
    if (state.document.isNotEmpty()) Panel(onClick = onTeach, padding = 10.dp) {
        Line(stringResource(R.string.cover_something_wrong_or_missing), subtitle = stringResource(R.string.cover_show_app_once_where_stands), leading = { Glyph(Ui.drawable.ic_school, size = 28.dp) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) })
    }
    Text(stringResource(R.string.cover_how_amount_written), style = MaterialTheme.typography.labelLarge)
    Pills(AmountStyle.entries, desk?.amount ?: AmountStyle.POINT, viewModel::setAmountStyle, { it.sample })
    for (field in CoverField.entries.filter { it != CoverField.AGENT_TITLE && it != CoverField.AGENT_DETAILS }) {
        val trailing: (@Composable () -> Unit)? = when (field) {
            CoverField.MOBILE -> { { IconButton({ people = true }) { Glyph(Ui.drawable.ic_contacts, label = stringResource(R.string.cover_pick_from_contacts)) } } }
            CoverField.REGION -> { { IconButton({ places = true }) { Glyph(Ui.drawable.ic_search, label = stringResource(R.string.cover_find_pin_code)) } } }
            CoverField.EXPIRY -> { { IconButton({ dates = true }) { Glyph(Ui.drawable.ic_calendar_month, label = stringResource(R.string.cover_pick_day)) } } }
            else -> null
        }
        OutlinedTextField(
            state.cover.text(field), { viewModel.setText(field, it) }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) { viewModel.remember(); viewModel.choose(field.ordinal) } }, label = { Text(field.label) }, minLines = field.lines, maxLines = 4,
            singleLine = field.lines == 1, trailingIcon = trailing, shape = MaterialTheme.shapes.large,
        )
        if (field == CoverField.MOBILE && state.likely.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.likely.forEach { s -> Pill("${s.name} ${s.number.takeLast(10)}", false, icon = Ui.drawable.ic_person) { viewModel.remember(); viewModel.pick(s) } }
            }
        }
    }
    state.cover.notes.forEach { n ->
        OutlinedTextField(
            n.text, { viewModel.setNote(n.id, it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.cover_free_text)) }, trailingIcon = { IconButton({ viewModel.removeNote(n.id) }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.cover_delete)) } }, shape = MaterialTheme.shapes.large,
        )
    }
    BigButton(stringResource(R.string.cover_add_text), viewModel::addNote, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add, tonal = true)
    if (people) PeopleSheet(stringResource(R.string.cover_whose_policy), state.policy, { people = false }) { viewModel.remember(); viewModel.pick(it); people = false; viewModel.suggest() }
    if (places) PinSheet({ places = false }) { pin -> viewModel.remember(); viewModel.setText(CoverField.REGION, CoverFiller.region("KERALA", pin)); places = false }
    if (dates) DayDialog({ dates = false }) { day -> viewModel.remember(); viewModel.setText(CoverField.EXPIRY, "Expiry Date\n$day"); dates = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val picker = rememberDatePickerState()
    DatePickerDialog(onDismiss, {
        TextButton({
            picker.selectedDateMillis?.let { ms ->
                val format = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
                onPick(format.format(Date(ms)))
            }
        }) { Text(stringResource(R.string.cover_done)) }
    }) { DatePicker(picker, Modifier.verticalScroll(rememberScrollState())) }
}

/** All post offices of Kerala, found by name, district or PIN code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    var text by remember { mutableStateOf("") }
    val found = remember(text) { if (text.length < 2) emptyList() else PinDirectory.kerala.search(text).take(MOST_PLACES) }
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.cover_find_pin_code), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.cover_post_office_district_or_pin)) }, singleLine = true, shape = MaterialTheme.shapes.large)
        LazyColumn(Modifier.heightIn(min = 120.dp, max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(found) { p -> Line(p.name, subtitle = p.district, trailing = { Text(p.pin, style = MaterialTheme.typography.titleMedium) }, onClick = { onPick(p.pin) }) }
        }
    }
}

@Composable
internal fun ColumnScope.Places(state: CoverState, viewModel: CoverViewModel) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CoverField.entries.forEach { f -> Pill(f.label, state.part == f.ordinal) { viewModel.choose(f.ordinal) } }
        state.cover.notes.forEachIndexed { i, n -> Pill(n.text.take(16).ifBlank { stringResource(R.string.cover_free_text) }, state.part == CoverField.entries.size + i) { viewModel.choose(CoverField.entries.size + i) } }
    }
    val style = state.style
    if (style == null) {
        GuideArt(Guide.WRITE, Modifier.fillMaxWidth().heightIn(max = 180.dp))
        Text(stringResource(R.string.cover_pick_text_above_or_tap), style = MaterialTheme.typography.bodyLarge)
    } else {
        val part = state.part
        Panel {
            Dial(stringResource(R.string.cover_from_left), style.left, 0f..100f, { v -> viewModel.restyle(part) { it.copy(left = v) } }, step = 0.1f)
            Dial(stringResource(R.string.cover_from_top), style.top, 0f..100f, { v -> viewModel.restyle(part) { it.copy(top = v) } }, step = 0.1f)
            Dial(stringResource(R.string.cover_size), style.size, 4f..90f, { v -> viewModel.restyle(part) { it.copy(size = v) } })
            Dial(stringResource(R.string.cover_angle), style.angle, 0f..360f, { v -> viewModel.restyle(part) { it.copy(angle = v) } })
            Dial(stringResource(R.string.cover_line_height), style.lineHeight * 100, 80f..240f, { v -> viewModel.restyle(part) { it.copy(lineHeight = v / 100) } })
            SwitchLine(stringResource(R.string.cover_bold), style.bold, { v -> viewModel.remember(); viewModel.restyle(part) { it.copy(bold = v) } })
            SwitchLine(stringResource(R.string.cover_frame_around), style.border, { v -> viewModel.remember(); viewModel.restyle(part) { it.copy(border = v) } })
            Pills(CoverAlign.entries, style.align, { v -> viewModel.remember(); viewModel.restyle(part) { it.copy(align = v) } }, { when (it) { CoverAlign.LEFT -> stringResource(R.string.cover_left); CoverAlign.CENTER -> stringResource(R.string.cover_middle); CoverAlign.RIGHT -> stringResource(R.string.cover_right) } })
            ToolRow(gap = 10.dp) {
                val name = stringResource(R.string.cover_colour)
                COLORS.forEach { c ->
                    val on = style.color == c.toInt()
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color(c)).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape).semantics { contentDescription = name }
                            .clickable(role = Role.Button) { viewModel.remember(); viewModel.restyle(part) { it.copy(color = c.toInt()) } },
                    )
                }
            }
        }
    }
    BigButton(stringResource(R.string.cover_put_everything_back_its_place), viewModel::resetPlaces, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_restart_alt, tonal = true)
    BigButton(stringResource(R.string.cover_use_these_places_every_cover), viewModel::keepPlaces, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_save, tonal = true)
}

/** Seals are typed once. After that every new cover has the chosen one already. */
@Composable
internal fun ColumnScope.Seals(state: CoverState, desk: CoverDesk?, viewModel: CoverViewModel) {
    var editing by remember { mutableStateOf<AgentSeal?>(null) }
    var going by remember { mutableStateOf<AgentSeal?>(null) }
    val seals = desk?.seals.orEmpty()
    if (seals.isEmpty()) Note(stringResource(R.string.cover_type_seal_once_after_every), icon = Ui.drawable.ic_approval)
    seals.forEach { s ->
        val on = desk?.chosen?.id == s.id
        Panel(onClick = { viewModel.useSeal(s) }, padding = 12.dp, container = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.titleSmall)
                    Text(s.details, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton({ editing = s }) { Glyph(Ui.drawable.ic_edit, label = stringResource(R.string.cover_change)) }
                IconButton({ going = s }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.cover_delete)) }
            }
        }
    }
    BigButton(stringResource(R.string.cover_new_seal), { editing = AgentSeal(UUID.randomUUID().toString(), state.cover.text(CoverField.AGENT_TITLE).takeIf { seals.isEmpty() }.orEmpty(), state.cover.text(CoverField.AGENT_DETAILS).takeIf { seals.isEmpty() }.orEmpty()) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add, tonal = true)
    editing?.let { seal -> SealDialog(seal, { editing = null }) { viewModel.saveSeal(it); editing = null } }
    going?.let { seal -> AskFirst(stringResource(R.string.cover_delete_seal), seal.details.ifBlank { seal.title }, stringResource(R.string.cover_delete), { going = null }) { viewModel.deleteSeal(seal) } }
}

@Composable
private fun SealDialog(seal: AgentSeal, onDismiss: () -> Unit, onDone: (AgentSeal) -> Unit) {
    var title by remember { mutableStateOf(seal.title) }
    var details by remember { mutableStateOf(seal.details) }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.cover_seal)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.cover_top_lines_example_insurance_advisor)) }, minLines = 2, shape = MaterialTheme.shapes.medium)
                OutlinedTextField(details, { details = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.cover_name_place_phone_numbers)) }, minLines = 2, shape = MaterialTheme.shapes.medium)
            }
        },
        confirmButton = { Button({ onDone(seal.copy(title = title.trim(), details = details.trim())) }, enabled = title.isNotBlank() || details.isNotBlank()) { Text(stringResource(R.string.cover_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cover_cancel)) } },
    )
}

@Composable
internal fun ColumnScope.Earlier(desk: CoverDesk?, viewModel: CoverViewModel, onOpened: () -> Unit) {
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var going by remember { mutableStateOf<KeptCover?>(null) }
    val kept = desk?.kept.orEmpty()
    if (kept.isEmpty()) Text(stringResource(R.string.cover_covers_print_kept_here_so), style = MaterialTheme.typography.bodyLarge)
    if (picked.isNotEmpty()) BigButton(if (picked.size == 1) stringResource(R.string.cover_print_1_cover) else stringResource(R.string.cover_print_covers, picked.size), { viewModel.preview(kept.filter { it.id in picked }.map { it.cover }) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print)
    val days = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    kept.forEach { k ->
        val on = k.id in picked
        Panel(onClick = { viewModel.open(k); onOpened() }, padding = 10.dp, container = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ picked = if (on) picked - k.id else picked + k.id }) { Glyph(if (on) Ui.drawable.ic_check_circle_fill else Ui.drawable.ic_circle, label = stringResource(R.string.cover_pick)) }
                Column(Modifier.weight(1f)) {
                    Text(k.cover.text(CoverField.NAME).trimEnd(',').ifBlank { stringResource(R.string.cover_no_name) }, style = MaterialTheme.typography.titleMedium)
                    Text("${k.cover.text(CoverField.VEHICLE)} \u00b7 ${days.format(Date(k.made))}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ going = k }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.cover_delete)) }
            }
        }
    }
    going?.let { k -> AskFirst(stringResource(R.string.cover_delete_cover), k.cover.text(CoverField.NAME).trimEnd(',').ifBlank { stringResource(R.string.cover_no_name) }, stringResource(R.string.cover_delete), { going = null }) { picked = picked - k.id; viewModel.forget(k) } }
}

private const val MOST_PLACES = 40
private val COLORS = listOf(0xFF006666, 0xFF330033, 0xFF0000FF, 0xFF000000, 0xFFB00020, 0xFF15803D, 0xFF7C3AED, 0xFFC2410C)
