package app.printnest.feature.design

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.printnest.core.design.Calendars
import app.printnest.core.design.DayMark
import app.printnest.core.design.DayNote
import app.printnest.core.design.Design
import app.printnest.core.design.MonthItem
import app.printnest.core.parts.ColorStrip
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Line
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import java.text.DateFormatSymbols
import java.time.DayOfWeek
import java.time.YearMonth
import java.util.Locale
import app.printnest.core.ui.R as Ui

/** The user's own days: birthdays, renewals, codes. As many as wanted, also several on one day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DaySheet(design: Design, open: MonthItem?, onDismiss: () -> Unit, onChange: (List<DayNote>) -> Unit) = ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    val names = remember { DateFormatSymbols.getInstance(Locale.ENGLISH).shortMonths.take(12) }
    val months = remember(design.pages) { design.pages.flatMap { p -> p.items.filterIsInstance<MonthItem>() } }
    val year = months.firstOrNull()?.year ?: 2027
    // It begins with the month that is on the screen.
    var month by remember { mutableIntStateOf(open?.month ?: 1) }
    var day by remember { mutableIntStateOf(1) }
    var text by remember { mutableStateOf("") }
    var color by remember { mutableIntStateOf(FIRST) }
    var mark by remember { mutableStateOf(DayMark.CIRCLE) }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.design_my_days), style = MaterialTheme.typography.headlineSmall)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { names.forEachIndexed { i, n -> Pill(n, month == i + 1) { month = i + 1 } } }
        val shown = months.firstOrNull { it.month == month }
        val first = YearMonth.of(shown?.year ?: year, month)
        val chosen = day.coerceAtMost(first.lengthOfMonth())
        DayGrid(first, shown?.weekStart ?: 7, chosen, design.notes) { day = it }
        OutlinedTextField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.design_birthday_renewal_code_or_note)) }, shape = MaterialTheme.shapes.large)
        ColorStrip(color) { color = it }
        Pills(DayMark.entries, mark, { mark = it }, { it.label })
        BigButton(stringResource(R.string.design_add_day), { onChange(design.notes + DayNote(month, chosen, text.trim(), color, 0, mark)); text = "" }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add)
        Pill(stringResource(R.string.design_holidays_never_move), false, icon = Ui.drawable.ic_calendar_month) { onChange((design.notes + Calendars.usualDays(year)).distinctBy { listOf(it.month, it.day, it.text) }) }
        design.notes.sortedWith(compareBy({ it.month }, { it.day })).forEach { n ->
            Line(
                n.text.ifBlank { "\u2022" }, subtitle = "${n.day} ${names[n.month - 1]}", leading = { Box(Modifier.size(22.dp).clip(CircleShape).background(Color(n.color))) },
                trailing = { IconButton({ onChange(design.notes - n) }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.design_delete)) } },
            )
        }
    }
}

/** The month as it is on the calendar. A tap picks the day, and days that have a note already show its colour. */
@Composable
private fun DayGrid(month: YearMonth, weekStart: Int, day: Int, notes: List<DayNote>, onPick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(Modifier.fillMaxWidth()) {
        repeat(7) { i -> Text(DayOfWeek.of((weekStart - 1 + i) % 7 + 1).getDisplayName(java.time.format.TextStyle.NARROW, Locale.ENGLISH), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
    }
    val before = (month.atDay(1).dayOfWeek.value - weekStart).mod(7)
    val cells = List(before) { 0 } + (1..month.lengthOfMonth())
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { i ->
                val d = week.getOrNull(i) ?: 0
                val on = d == day
                Box(Modifier.weight(1f).height(42.dp), contentAlignment = Alignment.Center) {
                    if (d > 0) Column(
                        Modifier.size(40.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent).selectable(on, role = Role.Button) { onPick(d) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("$d", color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
                        notes.firstOrNull { it.fits(month.year, month.monthValue, d) }?.let { Box(Modifier.size(6.dp).clip(CircleShape).background(Color(it.color))) }
                    }
                }
            }
        }
    }
}

private const val FIRST = 0xFFD32F2F.toInt()
