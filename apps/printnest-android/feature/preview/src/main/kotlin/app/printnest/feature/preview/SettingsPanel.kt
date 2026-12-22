package app.printnest.feature.preview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.printnest.core.model.ColorMode
import app.printnest.core.model.Dither
import app.printnest.core.model.Duplex
import app.printnest.core.model.Margins
import app.printnest.core.model.Orientation
import app.printnest.core.model.PageFilter
import app.printnest.core.model.PageRangeResult
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Quality
import app.printnest.core.model.Scaling
import app.printnest.core.ui.Badge
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.Stepper
import app.printnest.core.ui.SwitchLine
import app.printnest.print.ipp.IppMapping
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

@Composable
internal fun SettingsPanel(state: PreviewState, viewModel: PreviewViewModel, onAddPrinter: () -> Unit, onSave: () -> Unit, onSystem: () -> Unit) {
    val s = state.settings
    val o = state.options
    var choosing by remember { mutableStateOf(false) }
    var papers by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(false) }

    Panel(onClick = { choosing = true }, padding = 12.dp) {
        Line(
            state.printer?.displayName ?: stringResource(R.string.preview_choose_printer), subtitle = state.printer?.capabilities?.makeAndModel?.ifBlank { state.printer.endpoint.type.label } ?: stringResource(R.string.preview_also_save_as_pdf_or),
            leading = { Badge(Ui.drawable.ic_print, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) },
        )
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.preview_copies), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Stepper(s.copies, { n -> viewModel.change { it.copy(copies = n) } }, 1..PrintSettings.MAX_COPIES, stringResource(R.string.preview_copies))
        }
        if (s.copies > 1) SwitchLine(stringResource(R.string.preview_keep_each_copy_together), s.collate, { v -> viewModel.change { it.copy(collate = v) } }, subtitle = stringResource(R.string.preview_pages_1_2_3_then))
        PageRangeField(state, viewModel)
    }

    Panel {
        Heading(stringResource(R.string.preview_paper))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val near = (listOf(s.paper) + o.papers).distinctBy { it.id }.take(5)
            near.forEach { p -> Pill(p.label, p.id == s.paper.id) { viewModel.change { it.copy(paper = p) } } }
            Pill(stringResource(R.string.preview_more_sizes), false, icon = Ui.drawable.ic_straighten) { papers = true }
        }
        if (o.mediaTypes.isNotEmpty()) {
            Heading(stringResource(R.string.preview_paper_type))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf<String?>(null) + o.mediaTypes.take(12)).forEach { m -> Pill(if (m == null) stringResource(R.string.preview_automatic) else paperType(m), m == s.mediaType) { viewModel.change { it.copy(mediaType = m) } } }
            }
        }
        if (o.qualities.size > 1) {
            Heading(stringResource(R.string.preview_quality))
            Pills(o.qualities, s.quality, { v -> viewModel.change { it.copy(quality = v) } }, { when (it) { Quality.DRAFT -> stringResource(R.string.preview_draft); Quality.NORMAL -> stringResource(R.string.preview_normal); Quality.HIGH -> stringResource(R.string.preview_best) } })
        }
        if (o.borderless.enabled) SwitchLine(stringResource(R.string.preview_borderless), s.borderless, { v -> viewModel.change { it.copy(borderless = v) } }, subtitle = stringResource(R.string.preview_print_edge_paper))
        Heading(stringResource(R.string.preview_colour))
        Pills(ColorMode.entries, s.color, { v -> viewModel.change { it.copy(color = v) } }, { if (it == ColorMode.COLOR) stringResource(R.string.preview_colour) else stringResource(R.string.preview_black_white) }, enabled = { it == ColorMode.MONO || o.color.enabled })
        Reason(o.color.enabled, o.color.reason)
        Heading(stringResource(R.string.preview_two_sided))
        Pills(
            Duplex.entries, s.duplex, { v -> viewModel.change { it.copy(duplex = v) } },
            { when (it) { Duplex.NONE -> stringResource(R.string.preview_one_side); Duplex.LONG_EDGE -> stringResource(R.string.preview_both_sides_long_edge); Duplex.SHORT_EDGE -> stringResource(R.string.preview_both_sides_short_edge) } }, enabled = { it == Duplex.NONE || o.duplex.enabled },
        )
        Reason(o.duplex.enabled, o.duplex.reason)
    }

    Panel {
        Heading(stringResource(R.string.preview_layout))
        Pills(Orientation.entries, s.orientation, { v -> viewModel.change { it.copy(orientation = v) } }, { when (it) { Orientation.AUTO -> stringResource(R.string.preview_auto); Orientation.PORTRAIT -> stringResource(R.string.preview_upright); Orientation.LANDSCAPE -> stringResource(R.string.preview_sideways) } })
        Pills(Scaling.entries, s.scaling, { v -> viewModel.change { it.copy(scaling = v) } }, { when (it) { Scaling.FIT -> stringResource(R.string.preview_fit); Scaling.FILL -> stringResource(R.string.preview_fill); Scaling.ACTUAL -> stringResource(R.string.preview_actual_size); Scaling.CUSTOM -> stringResource(R.string.preview_custom) } })
        if (s.scaling == Scaling.CUSTOM) {
            Text(stringResource(R.string.preview_size, s.customScalePercent))
            Slider(s.customScalePercent.toFloat(), { v -> viewModel.change { it.copy(customScalePercent = v.roundToInt()) } }, valueRange = 25f..200f)
        }
        Heading(stringResource(R.string.preview_pages_each_sheet))
        Pills(
            PrintSettings.PAGES_PER_SHEET, s.pagesPerSheet, { v -> viewModel.change { it.copy(pagesPerSheet = v, booklet = false, posterGrid = 1) } }, { it.toString() }, enabled = { it == 1 || o.layout.enabled },
        )
        Reason(o.layout.enabled, o.layout.reason)
    }

    TextButton({ more = !more }) {
        Glyph(if (more) Ui.drawable.ic_arrow_upward else Ui.drawable.ic_tune)
        Text(if (more) stringResource(R.string.preview_fewer_options) else stringResource(R.string.preview_more_options), Modifier.padding(start = 8.dp))
    }
    AnimatedVisibility(more) { MoreOptions(state, viewModel) }

    if (choosing) PrinterSheet(state, viewModel, { choosing = false }, onAddPrinter, onSave, onSystem)
    if (papers) PaperSheet(state, viewModel) { papers = false }
}

/** Everyday names for the paper types that printers report. */
@Composable
private fun paperType(keyword: String): String = when (keyword) {
    "stationery" -> stringResource(R.string.preview_plain_paper)
    "photographic-glossy" -> stringResource(R.string.preview_glossy_photo_paper)
    "photographic-semi-gloss", "photographic-satin" -> stringResource(R.string.preview_semi_gloss_photo_paper)
    "photographic-high-gloss" -> stringResource(R.string.preview_ultra_glossy_photo_paper)
    "photographic-matte" -> stringResource(R.string.preview_matte_paper)
    "photographic" -> stringResource(R.string.preview_photo_paper)
    "envelope" -> stringResource(R.string.preview_envelope)
    else -> IppMapping.readable(keyword)
}

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

/** Explains why an option is switched off for this printer. */
@Composable
private fun Reason(enabled: Boolean, reason: String) {
    if (!enabled && reason.isNotBlank()) Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PageRangeField(state: PreviewState, viewModel: PreviewViewModel) {
    val bad = state.rangeError
    val total = state.document?.pageCount ?: 0
    if (total <= 1) return
    OutlinedTextField(
        state.settings.pageRange, { v -> viewModel.change { it.copy(pageRange = v) } }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.preview_pages)) }, placeholder = { Text(stringResource(R.string.preview_all_or_1_3_5)) }, singleLine = true,
        isError = bad != null, shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        supportingText = {
            Text(
                when (bad?.reason) {
                    null -> stringResource(R.string.preview_document_has_pages, total)
                    PageRangeResult.Reason.BEYOND_LAST_PAGE -> stringResource(R.string.preview_there_only_pages, total)
                    PageRangeResult.Reason.REVERSED -> stringResource(R.string.preview_put_smaller_number_first)
                    PageRangeResult.Reason.ZERO_OR_NEGATIVE -> stringResource(R.string.preview_pages_start_at_1)
                    else -> stringResource(R.string.preview_use_form_such_as_1)
                },
            )
        },
    )
}

@Composable
private fun MoreOptions(state: PreviewState, viewModel: PreviewViewModel) {
    val s = state.settings
    val o = state.options
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            if (!o.borderless.enabled) SwitchLine(stringResource(R.string.preview_borderless), false, {}, subtitle = o.borderless.reason, enabled = false)
            if (!s.borderless) {
                Text(stringResource(R.string.preview_margins_mm, s.margins.leftMm.roundToInt()))
                Slider(s.margins.leftMm.coerceIn(o.edgeMm, 30f), { v -> viewModel.change { it.copy(margins = Margins.all(v.roundToInt().toFloat())) } }, valueRange = o.edgeMm..30f)
            }
            SwitchLine(stringResource(R.string.preview_lines_around_pages), s.pageBorders, { v -> viewModel.change { it.copy(pageBorders = v) } })
            SwitchLine(
                stringResource(R.string.preview_booklet), s.booklet, { v -> viewModel.change { it.copy(booklet = v, pagesPerSheet = 1, posterGrid = 1, duplex = if (v && o.duplex.enabled) Duplex.SHORT_EDGE else it.duplex) } },
                subtitle = stringResource(R.string.preview_two_pages_each_side_order), enabled = o.layout.enabled,
            )
        }
        Panel {
            Heading(stringResource(R.string.preview_poster))
            Pills(listOf(1, 2, 3, 4), s.posterGrid, { v -> viewModel.change { it.copy(posterGrid = v, pagesPerSheet = 1, booklet = false) } }, { if (it == 1) stringResource(R.string.preview_off) else stringResource(R.string.preview_x_sheets, it) }, enabled = { it == 1 || o.layout.enabled })
            Heading(stringResource(R.string.preview_which_pages))
            Pills(PageFilter.entries, s.pageFilter, { v -> viewModel.change { it.copy(pageFilter = v) } }, { when (it) { PageFilter.ALL -> stringResource(R.string.preview_all); PageFilter.ODD -> stringResource(R.string.preview_odd_only); PageFilter.EVEN -> stringResource(R.string.preview_even_only) } })
            SwitchLine(stringResource(R.string.preview_last_page_first), s.reverseOrder, { v -> viewModel.change { it.copy(reverseOrder = v) } })
        }
        if (o.trays.isNotEmpty()) {
            Panel {
                Heading(stringResource(R.string.preview_paper_tray))
                Pills(listOf<String?>(null) + o.trays, s.tray, { v -> viewModel.change { it.copy(tray = v) } }, { if (it == null) stringResource(R.string.preview_automatic) else IppMapping.readable(it) })
            }
        }
        if (o.dither.enabled) {
            Panel {
                Heading(stringResource(R.string.preview_black_dots))
                Pills(Dither.entries, s.dither, { v -> viewModel.change { it.copy(dither = v) } }, { when (it) { Dither.THRESHOLD -> stringResource(R.string.preview_text_2); Dither.FLOYD_STEINBERG -> stringResource(R.string.preview_photo); Dither.ORDERED -> stringResource(R.string.preview_pattern) } })
                Text(stringResource(R.string.preview_darkness, s.threshold))
                Slider(s.threshold.toFloat(), { v -> viewModel.change { it.copy(threshold = v.roundToInt()) } }, valueRange = 60f..220f)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrinterSheet(state: PreviewState, viewModel: PreviewViewModel, onDismiss: () -> Unit, onAddPrinter: () -> Unit, onSave: () -> Unit, onSystem: () -> Unit) {
    ModalBottomSheet(onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            item { Text(stringResource(R.string.preview_print_2), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp)) }
            items(state.printers, key = { it.id }) { p ->
                Line(p.displayName, subtitle = p.endpoint.type.label, leading = { RadioButton(p.id == state.printer?.id, null) }, onClick = { viewModel.choose(p); onDismiss() })
            }
            item { Line(stringResource(R.string.preview_add_printer_2), leading = { Glyph(Ui.drawable.ic_add) }, onClick = { onDismiss(); onAddPrinter() }) }
            item { Line(stringResource(R.string.preview_save_as_pdf), leading = { Glyph(Ui.drawable.ic_save) }, onClick = { onDismiss(); onSave() }) }
            item { Line(stringResource(R.string.preview_android_print_dialog), subtitle = stringResource(R.string.preview_printers_need_their_maker_s), leading = { Glyph(Ui.drawable.ic_open_in_new) }, onClick = { onDismiss(); onSystem() }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaperSheet(state: PreviewState, viewModel: PreviewViewModel, onDismiss: () -> Unit) {
    var width by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    val w = width.toFloatOrNull()
    val h = height.toFloatOrNull()
    val valid = w != null && h != null && w in Papers.CUSTOM_MIN_MM..Papers.CUSTOM_MAX_MM && h in Papers.CUSTOM_MIN_MM..Papers.CUSTOM_MAX_MM
    ModalBottomSheet(onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().heightIn(max = 620.dp)) {
            item { Text(stringResource(R.string.preview_paper_size), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp)) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val number = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    OutlinedTextField(width, { width = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.preview_width_mm)) }, singleLine = true, keyboardOptions = number, shape = MaterialTheme.shapes.medium)
                    OutlinedTextField(height, { height = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.preview_height_mm)) }, singleLine = true, keyboardOptions = number, shape = MaterialTheme.shapes.medium)
                    Button(
                        {
                            if (w != null && h != null) viewModel.change { it.copy(paper = Papers.custom(w, h)) }
                            onDismiss()
                        },
                        enabled = valid,
                    ) { Text(stringResource(R.string.preview_use)) }
                }
            }
            items(state.options.papers, key = { it.id + it.pwgName }) { p ->
                Line(p.label, subtitle = p.dimensionsLabel, leading = { RadioButton(p.id == state.settings.paper.id, null) }, onClick = { viewModel.change { it.copy(paper = p) }; onDismiss() })
            }
        }
    }
}
