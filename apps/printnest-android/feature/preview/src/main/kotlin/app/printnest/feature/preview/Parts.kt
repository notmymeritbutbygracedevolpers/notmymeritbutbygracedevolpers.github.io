package app.printnest.feature.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.printnest.core.model.ColorMode
import app.printnest.core.model.PrintPart
import app.printnest.core.model.PrintSettings
import app.printnest.core.parts.PeopleSheet
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.Policy
import app.printnest.core.policy.Suggestion
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.R as Ui

/** Tells one way of printing in a few words, such as 1 colour + 2 black and white. */
@Composable
internal fun wordsFor(parts: List<PrintPart>): String {
    val color = stringResource(R.string.preview_colour)
    val mono = stringResource(R.string.preview_black_white)
    return parts.joinToString(" + ") { p -> "${p.copies} ${if (p.color == ColorMode.COLOR) color else mono}" + (if (p.pages.isBlank()) "" else " (${p.pages})") + if (p.mono.isBlank()) "" else " (${p.mono} $mono)" }
}

/** Copies and colour. A second line makes the same pages come once more in another way, without going back. */
@Composable
internal fun CopiesPanel(state: PreviewState, viewModel: PreviewViewModel) = Panel {
    PartLines(state, viewModel)
    if (state.ideas.isNotEmpty()) Ideas(state, viewModel)
}

/** What was printed before with papers like this one. One tap sets it again. */
@Composable
private fun Ideas(state: PreviewState, viewModel: PreviewViewModel) {
    Text(stringResource(R.string.preview_like_last_time), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.ideas.forEach { idea -> Pill(wordsFor(idea), state.ways == idea, icon = Ui.drawable.ic_history) { viewModel.useIdea(idea) } }
    }
}

@Composable
private fun PartLines(state: PreviewState, viewModel: PreviewViewModel) {
    val s = state.settings
    val canColor = state.options.color.enabled
    if (state.parts.isEmpty()) {
        PartLine(PrintPart(s.copies, s.color), canColor, { p -> viewModel.change { it.copy(copies = p.copies, color = p.color) } }, null)
        if (canColor) {
            val other = if (s.color == ColorMode.COLOR) ColorMode.MONO else ColorMode.COLOR
            Pill(if (other == ColorMode.MONO) stringResource(R.string.preview_also_black_white) else stringResource(R.string.preview_also_colour), false, icon = Ui.drawable.ic_add) { viewModel.setParts(listOf(PrintPart(s.copies, s.color), PrintPart(1, other))) }
        } else if (state.options.color.reason.isNotBlank()) {
            Text(state.options.color.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        state.parts.forEachIndexed { i, part ->
            PartLine(part, canColor, { p -> viewModel.setParts(state.parts.mapIndexed { n, old -> if (n == i) p else old }) }, if (state.parts.size > 1) ({ viewModel.setParts(state.parts.filterIndexed { n, _ -> n != i }) }) else null)
        }
        if (state.parts.size < MOST_PARTS) Pill(stringResource(R.string.preview_one_more_way), false, icon = Ui.drawable.ic_add) { viewModel.setParts(state.parts + PrintPart(1, ColorMode.MONO)) }
    }
}

@Composable
private fun PartLine(part: PrintPart, canColor: Boolean, onChange: (PrintPart) -> Unit, onRemove: (() -> Unit)?) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val color = part.color == ColorMode.COLOR
    Row(
        Modifier.weight(1f).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(canColor, role = Role.Button) { onChange(part.copy(color = if (color) ColorMode.MONO else ColorMode.COLOR)) }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Drop(color)
        Text(if (color) stringResource(R.string.preview_colour_2) else stringResource(R.string.preview_black_white_2), style = MaterialTheme.typography.labelLarge, maxLines = 2, lineHeight = 16.sp, modifier = Modifier.weight(1f))
        if (canColor) Glyph(Ui.drawable.ic_swap_horiz, size = 18.dp, label = stringResource(R.string.preview_change))
    }
    Stepper(part.copies, { onChange(part.copy(copies = it)) }, 1..PrintSettings.MAX_COPIES, stringResource(R.string.preview_copies), onRemove = onRemove)
}

/** A round spot in all inks, or in greys, so nobody has to read. */
@Composable
internal fun Drop(color: Boolean, size: androidx.compose.ui.unit.Dp = 30.dp) = Box(Modifier.size(size).clip(CircleShape).background(if (color) Brush.sweepGradient(listOf(Inks.Cyan, Inks.Green, Inks.Yellow, Inks.Magenta, Inks.Cyan)) else Brush.sweepGradient(listOf(Color.Black, Color.LightGray, Color.Gray, Color.Black))))

/** A policy that was recognised: what it says, the usual copies, and the cover. One button prints all of it. */
@Composable
internal fun PolicyPanel(state: PreviewState, viewModel: PreviewViewModel, onPrint: () -> Unit, onCover: () -> Unit) {
    val policy = state.policy ?: return
    val cover = state.cover ?: return
    Panel(container = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(Ui.drawable.ic_verified, size = 30.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.preview_policy, policy.name.ifBlank { "\u2026" }), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(policy.insurer, policy.vehicle, policy.expiry?.toString().orEmpty()).filter { it.isNotBlank() }.joinToString(" \u00b7 "), style = MaterialTheme.typography.bodyMedium)
            }
        }
        PartLines(state, viewModel)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.preview_then_cover_colour), style = MaterialTheme.typography.titleMedium)
                Text(listOf(cover.text(CoverField.AMOUNT), cover.text(CoverField.MOBILE).ifBlank { stringResource(R.string.preview_no_phone_number_yet) }).filter { it.isNotBlank() }.joinToString(" \u00b7 "), style = MaterialTheme.typography.bodyMedium)
            }
            Switch(state.withCover, viewModel::setWithCover)
        }
        if (state.withCover && cover.phoneMissing) Phone(state, policy, viewModel::pick)
        if (state.ideas.size > 1) Ideas(state, viewModel)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(stringResource(R.string.preview_check_cover), onCover, Modifier.weight(1f), icon = Ui.drawable.ic_policy, tonal = true)
            BigButton(stringResource(R.string.preview_print_all), onPrint, Modifier.weight(1f), icon = Ui.drawable.ic_print_fill, enabled = state.canPrint && state.rangeError == null)
        }
    }
}

/** The insurer hides the phone number, so the customer is picked from the contacts. The most likely ones need one tap. */
@Composable
private fun Phone(state: PreviewState, policy: Policy, onPick: (Suggestion) -> Unit) {
    var people by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glyph(Ui.drawable.ic_person_search, size = 26.dp)
        Text(stringResource(R.string.preview_phone_number_hidden_whose_policy), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.likely.forEach { p -> Pill("${p.name} \u00b7 ${p.number}", false, icon = Ui.drawable.ic_person) { onPick(p) } }
        Pill(stringResource(R.string.preview_contacts), false, icon = Ui.drawable.ic_contacts) { people = true }
    }
    if (people) PeopleSheet(stringResource(R.string.preview_whose_policy), policy, { people = false }) { onPick(it); people = false }
}

private const val MOST_PARTS = 5
