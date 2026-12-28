package app.printnest.feature.hub

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.printnest.core.hub.Client
import app.printnest.core.hub.Clients
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Due
import app.printnest.core.hub.Money
import app.printnest.core.hub.Renewals
import app.printnest.core.parts.start
import app.printnest.core.policy.Day
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.isSideways
import app.printnest.hub.data.HubFiles
import app.printnest.hub.data.today
import java.util.Calendar
import java.util.TimeZone
import app.printnest.core.ui.R as Ui

/** As many of the [parts] as fit into one line, the one that counts most at its beginning. An amount that is cut in two would say something wrong. */
@Composable
internal fun Facts(parts: List<String>) = BoxWithConstraints {
    val pen = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyMedium
    val room = constraints.maxWidth
    val line = remember(parts, style, room) {
        parts.indices.reversed().map { parts.take(it + 1).joinToString(" \u00b7 ") }.firstOrNull { pen.measure(it, style, softWrap = false, maxLines = 1).size.width <= room } ?: parts.firstOrNull().orEmpty()
    }
    Text(line, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The photo of a client, or the first letters of the name on a colour that always stays the same. */
@Composable
internal fun Face(client: Client?, name: String, files: HubFiles, size: Dp, modifier: Modifier = Modifier) {
    val tiles = LocalExtras.current.tiles
    val (ground, ink) = tiles[(name.hashCode() and 0xFFFF) % tiles.size]
    val photo = client?.photo.orEmpty()
    val picture by produceState<Bitmap?>(null, photo) { value = if (photo.isEmpty()) null else files.picture(photo, FACE_PX) }
    Box(modifier.size(size).clip(CircleShape).background(ground), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown != null) Image(shown.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(Clients.letters(name), color = ink, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp, maxLines = 1)
    }
}

/** How near the end of a policy is, as a number that can be read from far away. */
@Composable
internal fun DaysLeft(contract: Contract, modifier: Modifier = Modifier) {
    val now = today()
    val left = Renewals.left(contract, now)
    val (ground, ink) = when (Renewals.due(contract, now)) {
        Due.LATE, Due.TODAY -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
        Due.WEEK -> Inks.Yellow to Inks.Key
        Due.MONTH -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(ground), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(if (left == null) "?" else "${kotlin.math.abs(left)}", color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(when { left == null -> stringResource(R.string.hub_no_date); left == 0 -> stringResource(R.string.hub_today); left < 0 -> stringResource(R.string.hub_days_ago); left == 1 -> stringResource(R.string.hub_day); else -> stringResource(R.string.hub_days) }, color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

internal fun Day.words(): String = "%02d-%02d-%04d".format(day, month, year)

private fun Day.millis(): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(year, month - 1, day) }.timeInMillis

private fun dayOf(millis: Long): Day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }.let { Day(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }

/** A field for a day. A tap opens the calendar, and the cross empties it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayField(label: String, day: Day?, onChange: (Day?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            day?.words().orEmpty(), {}, Modifier.fillMaxWidth(), readOnly = true, label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.large,
            trailingIcon = { if (day == null) Glyph(Ui.drawable.ic_calendar_month) else IconButton({ onChange(null) }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.hub_empty_field)) } },
        )
        Box(Modifier.matchParentSize().padding(end = 52.dp).clickable(role = Role.Button, onClickLabel = label) { open = true })
    }
    if (open) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = (day ?: today()).millis(), yearRange = 1920..2100)
        DatePickerDialog({ open = false }, { TextButton({ picker.selectedDateMillis?.let { onChange(dayOf(it)) }; open = false }) { Text(stringResource(R.string.hub_done)) } }) { DatePicker(picker, Modifier.verticalScroll(rememberScrollState())) }
    }
}

/** A field for a time of the day, in minutes since midnight. -1 is no time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeField(label: String, minute: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, needed: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            if (minute < 0) "" else "%02d:%02d".format(minute / 60, minute % 60), {}, Modifier.fillMaxWidth(), readOnly = true, label = { Text(label) }, singleLine = true, shape = MaterialTheme.shapes.large,
            trailingIcon = { if (minute < 0 || needed) Glyph(Ui.drawable.ic_alarm) else IconButton({ onChange(-1) }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.hub_empty_field)) } },
        )
        Box(Modifier.matchParentSize().padding(end = if (needed) 0.dp else 52.dp).clickable(role = Role.Button, onClickLabel = label) { open = true })
    }
    if (open) {
        val picker = rememberTimePickerState((if (minute < 0) 9 * 60 else minute) / 60, (if (minute < 0) 0 else minute) % 60, false)
        AlertDialog({ open = false }, { Button({ onChange(picker.hour * 60 + picker.minute); open = false }) { Text(stringResource(R.string.hub_done)) } }, text = { TimePicker(picker) })
    }
}

/** A field for rupees. What is typed counts as soon as it makes sense. */
@Composable
internal fun MoneyField(label: String, paise: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf(if (paise == 0L) "" else Money.plain(paise)) }
    // The value can also come from outside, for example when a rate is multiplied by a weight.
    LaunchedEffect(paise) { if ((Money.read(text) ?: 0) != paise) text = if (paise == 0L) "" else Money.plain(paise) }
    OutlinedTextField(
        text, { t -> text = t.filter { it.isDigit() || it == '.' || it == '-' }; if (text.isEmpty()) onChange(0) else Money.read(text)?.let(onChange) }, modifier, label = { Text(label) }, prefix = { Text("\u20b9") }, singleLine = true, shape = MaterialTheme.shapes.large,
        isError = text.isNotEmpty() && Money.read(text) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
internal fun WordField(label: String, text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, lines: Int = 1, type: KeyboardType = KeyboardType.Text) =
    OutlinedTextField(text, onChange, modifier, label = { Text(label) }, singleLine = lines == 1, minLines = lines, shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(keyboardType = type))

/** A sheet that opens in its full height and can be scrolled, so that nothing in it is cut off on a small phone or on one that lies on its side. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlainSheet(onDismiss: () -> Unit, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }

/** A sheet with fields. The button that saves stays in sight, however many fields there are, and also above the keyboard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormSheet(title: String, onDismiss: () -> Unit, ready: Boolean, onSave: () -> Unit, onDelete: (() -> Unit)? = null, fields: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val buttons: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                onDelete?.let { BigButton(stringResource(R.string.hub_delete), it, Modifier.weight(1f), icon = Ui.drawable.ic_delete, tonal = true) }
                BigButton(stringResource(R.string.hub_save), onSave, Modifier.weight(1f), enabled = ready, icon = Ui.drawable.ic_check)
            }
        }
        // On a phone that lies on its side there is no room for a row that always stays.
        val low = isSideways()
        Column(Modifier.navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                fields()
                if (low) buttons()
                Spacer(Modifier.height(2.dp))
            }
            if (!low) Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { buttons() }
        }
    }

/** Bars for a few months. The last one stands out. */
@Composable
internal fun Bars(values: List<Pair<String, Long>>, modifier: Modifier = Modifier) {
    val most = values.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val quiet = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val loud = MaterialTheme.colorScheme.primary
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, (name, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.fillMaxWidth().height(74.dp)) {
                    val high = (size.height * value / most).coerceAtLeast(4f)
                    val wide = (size.width * 0.62f).coerceAtMost(44.dp.toPx())
                    drawRoundRect(if (i == values.lastIndex) loud else quiet, Offset((size.width - wide) / 2, size.height - high), Size(wide, high), CornerRadius(6.dp.toPx()))
                }
                Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** Follows what a page has started: opens the preview, the editor or another app, and says what went wrong. */
@Composable
internal fun GoOn(viewModel: HubViewModel, work: HubWork, onDocument: (String) -> Unit, onDesign: (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(work.document, work.design, work.open) {
        val (document, design, open) = Triple(work.document, work.design, work.open)
        if (document == null && design == null && open == null) return@LaunchedEffect
        viewModel.seen()
        document?.let(onDocument)
        design?.let(onDesign)
        open?.let(context::start)
    }
    work.error?.let { e -> AlertDialog(viewModel::read, { Button(viewModel::read) { Text(stringResource(R.string.hub_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
    if (work.said.isNotEmpty()) AlertDialog(viewModel::read, { Button(viewModel::read) { Text(stringResource(R.string.hub_ok)) } }, text = { Text(work.said) })
}

@Composable
internal fun Amount(paise: Long, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) = Text(Money.rupees(paise), modifier, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)

private const val FACE_PX = 220
