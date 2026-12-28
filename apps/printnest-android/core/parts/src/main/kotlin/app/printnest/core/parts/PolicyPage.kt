package app.printnest.core.parts

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.policy.Messages
import app.printnest.core.policy.Policy
import app.printnest.core.policy.Tongue
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.ToolRow
import app.printnest.render.share.WhatsApp
import app.printnest.core.ui.R as Ui

/** Everything that goes to a customer on WhatsApp, one step after the other: the policy, the words with the amount and the next renewal, the reminder. */
@Composable
internal fun PolicyPage(parcel: Parcel, choice: FileChoice, viewModel: SendViewModel) {
    val policy = parcel.policy ?: return
    val known by viewModel.style.collectAsStateWithLifecycle()
    val style = known ?: return
    var app by remember { mutableStateOf(viewModel.whatsApps.first()) }
    var name by rememberSaveable { mutableStateOf("") }
    // The number, or a dash for somebody who is picked in WhatsApp itself.
    var number by rememberSaveable { mutableStateOf("") }
    var own by rememberSaveable { mutableStateOf<String?>(null) }
    var done by rememberSaveable { mutableIntStateOf(0) }
    if (viewModel.whatsApps.size > 1) Pills(viewModel.whatsApps, app, { app = it }, { it.label })
    if (number.isEmpty()) {
        PeopleList({ viewModel.suggestions(parcel) }, viewModel::search) {
            name = it.name
            number = it.number
            viewModel.picked(parcel, it.number)
        }
        BigButton(stringResource(R.string.parts_choose_whatsapp), { number = ANYBODY }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_chat, tonal = true)
        return
    }
    val to = number.takeIf { it != ANYBODY }.orEmpty()
    val tiles = LocalExtras.current.tiles
    Panel(padding = 8.dp, container = MaterialTheme.colorScheme.secondaryContainer) {
        Line(
            name.ifBlank { to.ifBlank { stringResource(R.string.parts_somebody_whatsapp) } }, subtitle = if (name.isBlank()) "" else to, leading = { Badge(Ui.drawable.ic_person, tiles[1].first, tiles[1].second, size = 42.dp) },
            trailing = { TextButton({ number = ""; name = ""; done = 0 }) { Text(stringResource(R.string.parts_change)) } },
        )
    }
    val text = own ?: viewModel.message(policy, style)
    OutlinedTextField(text, { own = it }, Modifier.fillMaxWidth().heightIn(max = 260.dp), label = { Text(stringResource(R.string.parts_words_customer)) }, shape = MaterialTheme.shapes.large, textStyle = MaterialTheme.typography.bodyMedium)
    ToolRow {
        Pill(Tongue.ENGLISH.label, !style.malayalam) { own = null; viewModel.setStyle(style.copy(malayalam = false)) }
        Pill(Tongue.MALAYALAM.label, style.malayalam) { own = null; viewModel.setStyle(style.copy(malayalam = true)) }
        // These words stand behind the amount, as in 7,371/- cash.
        for (paid in PAID) Pill(if (paid.isEmpty()) stringResource(R.string.parts_only_amount) else paid, style.paid == paid, icon = Ui.drawable.ic_payments) { own = null; viewModel.setStyle(style.copy(paid = paid)) }
    }
    Todo(1, stringResource(R.string.parts_send_policy), stringResource(R.string.parts_pdf_these_words), done and 1 != 0) { done = done or 1; viewModel.whatsApp(parcel, choice, app, to, text) }
    Todo(2, stringResource(R.string.parts_send_words), stringResource(R.string.parts_only_when_they_did_not), done and 2 != 0) { done = done or 2; viewModel.chat(app, to, text) }
    if (policy.expiry != null) {
        var open by rememberSaveable { mutableStateOf(false) }
        Todo(3, stringResource(R.string.parts_remind_next_renewal), stringResource(R.string.parts_event_chat_link_or_own), done and 4 != 0) { open = !open }
        if (open) Remind(policy, viewModel, app, to) { done = done or 4 }
    }
}

/** One step of several. It gets a tick when it was done, and can be done again. */
@Composable
private fun Todo(number: Int, title: String, subtitle: String, done: Boolean, onClick: () -> Unit) = Panel(onClick = onClick, padding = 10.dp) {
    Line(title, subtitle = subtitle, leading = {
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (done) Inks.Green else MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            if (done) Glyph(Ui.drawable.ic_check, tint = Color.White, label = stringResource(R.string.parts_done)) else Text("$number", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium)
        }
    }, trailing = { Glyph(Ui.drawable.ic_chevron_right) })
}

/** WhatsApp lets no other app make an event. So its words are copied, the chat opens, and three taps are left. */
@Composable
private fun Remind(policy: Policy, viewModel: SendViewModel, app: WhatsApp, to: String, onDone: () -> Unit) {
    val context = LocalContext.current
    var before by rememberSaveable { mutableIntStateOf(7) }
    val end = policy.expiry ?: return
    val (title, details) = Messages.event(policy)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.parts_so_many_days_before_end), style = MaterialTheme.typography.labelLarge)
        ToolRow { DAYS.forEach { d -> Pill("$d", before == d) { before = d } } }
        GuideArt(Guide.EVENT, Modifier.fillMaxWidth().heightIn(max = 190.dp).align(Alignment.CenterHorizontally))
        Text(stringResource(R.string.parts_event_whatsapp_tap_paper_clip, Messages.day(end.plusDays(-before))), style = MaterialTheme.typography.bodyMedium)
        BigButton(stringResource(R.string.parts_copy_name_open_chat), { onDone(); context.copy(title); viewModel.chat(app, to, "") }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_event_note)
        BigButton(stringResource(R.string.parts_send_link_customer_s_calendar), { onDone(); viewModel.chat(app, to, "$title\n$details\n\n${Messages.calendar(policy, before)}") }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_link, tonal = true)
        BigButton(stringResource(R.string.parts_put_into_my_own_calendar), { onDone(); viewModel.calendar(policy, before) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_calendar_month, tonal = true)
    }
}

private fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("PrintNest", text))
}

private const val ANYBODY = "-"
private val PAID = listOf("cash", "GPay", "")
private val DAYS = listOf(30, 15, 7, 3, 1)
