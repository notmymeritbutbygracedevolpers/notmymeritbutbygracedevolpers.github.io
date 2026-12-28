package app.printnest.feature.hub

import android.Manifest
import android.app.KeyguardManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.SwitchLine
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.halftone
import app.printnest.core.ui.rememberPermit
import app.printnest.core.ui.Line as Entry
import app.printnest.core.ui.R as Ui

/** The settings that only the hub has. Everything about printing is one tap further. */
@Composable
fun HubSettingsScreen(links: HubLinks, viewModel: HubViewModel = hiltViewModel(), portals: PortalsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val hosts by portals.hosts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var name by rememberSaveable(s.name) { mutableStateOf(s.name) }
    val news = rememberPermit(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList())
    LaunchedEffect(Unit) { portals.look() }
    Scaffold(topBar = { TopBar(stringResource(R.string.hub_settings_hub), links.back) }, containerColor = MaterialTheme.colorScheme.background) { inside ->
        Column(Modifier.fillMaxSize().padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WordField(stringResource(R.string.hub_name_2), name, { t -> name = t; viewModel.change { it.copy(name = t.trim()) } }, Modifier.fillMaxWidth())
            SectionTitle(stringResource(R.string.hub_reminders))
            if (!news.granted) Note(stringResource(R.string.hub_without_permission_notifications_phone_cannot), warning = true, action = stringResource(R.string.hub_allow), onAction = news::ask)
            Panel(padding = 8.dp) {
                SwitchLine(stringResource(R.string.hub_every_morning), s.morning, { on -> viewModel.change { it.copy(morning = on) } }, subtitle = stringResource(R.string.hub_renewals_jobs_birthdays_day_one))
                if (s.morning) TimeField(stringResource(R.string.hub_time), s.morningMinute, { m -> viewModel.change { it.copy(morningMinute = m) } }, Modifier.fillMaxWidth().padding(horizontal = 8.dp), needed = true)
            }
            Text(stringResource(R.string.hub_notice_each_policy_so_many), style = MaterialTheme.typography.titleMedium)
            ToolRow { listOf(60, 45, 30, 15, 10, 7, 5, 3, 1, 0).forEach { d -> Pill(if (d == 0) stringResource(R.string.hub_last_day) else "$d", d in s.steps) { viewModel.change { it.copy(steps = (if (d in it.steps) it.steps - d else it.steps + d).sortedDescending()) } } } }
            SectionTitle(stringResource(R.string.hub_books))
            Panel(padding = 8.dp) { SwitchLine(stringResource(R.string.hub_write_printed_policies_into_register), s.writeLines, { on -> viewModel.change { it.copy(writeLines = on) } }, subtitle = stringResource(R.string.hub_line_gets_its_ticks_file)) }
            SectionTitle(stringResource(R.string.hub_safety))
            val secure = context.getSystemService(KeyguardManager::class.java).isDeviceSecure
            Panel(padding = 8.dp) {
                SwitchLine(stringResource(R.string.hub_ask_screen_lock), s.lock && secure, { on -> viewModel.change { it.copy(lock = on) } }, subtitle = if (secure) stringResource(R.string.hub_finger_face_or_pin_phone) else stringResource(R.string.hub_set_screen_lock_settings_phone), enabled = secure)
                if (hosts.isNotEmpty()) Text(stringResource(R.string.hub_logins_kept), Modifier.padding(start = 8.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                hosts.sorted().forEach { h -> Entry(h, subtitle = stringResource(R.string.hub_tap_forget), leading = { Glyph(Ui.drawable.ic_key) }, trailing = { Glyph(Ui.drawable.ic_delete) }, onClick = { portals.forget(h) }) }
            }
            SectionTitle(stringResource(R.string.hub_more))
            TakeOver(viewModel, "")
            Panel(padding = 8.dp) {
                Entry(stringResource(R.string.hub_google_sheet_computer), subtitle = if (s.sheet.isEmpty()) stringResource(R.string.hub_not_linked_yet) else s.sheetName, leading = { Glyph(Ui.drawable.ic_cloud_sync) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { links.go("sheet") })
                Entry(stringResource(R.string.hub_widgets), subtitle = stringResource(R.string.hub_renewals_jobs_books_home_screen), leading = { Glyph(Ui.drawable.ic_widgets) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { links.go("widgets") })
                Entry(stringResource(R.string.hub_printing_look_notices), subtitle = stringResource(R.string.hub_paper_colours_dark_mode_cable), leading = { Glyph(Ui.drawable.ic_settings) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { links.go("settings") })
            }
        }
    }
}

/** Only there when PrintNest is on the phone as well. It shows its own question, and nothing is copied before the user has said yes. */
@Composable
private fun TakeOver(viewModel: HubViewModel, name: String, modifier: Modifier = Modifier) {
    if (!viewModel.printNest) return
    val work by viewModel.work.collectAsStateWithLifecycle()
    val answer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.data?.let { viewModel.takeOver(it, name) } }
    Panel(modifier, padding = 8.dp) {
        Entry(
            stringResource(R.string.hub_take_over_from_printnest), subtitle = work.error?.message ?: stringResource(R.string.hub_seal_covers_designs_printers_one), leading = { Glyph(Ui.drawable.ic_drive_file_move) },
            trailing = { if (work.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Glyph(Ui.drawable.ic_chevron_right) }, onClick = { answer.launch(viewModel.askPrintNest()) },
        )
    }
}

/** Shown once: the hub asks for a name and for the right to remind. */
@Composable
fun HubWelcome(onDone: () -> Unit, viewModel: HubViewModel = hiltViewModel()) {
    val extras = LocalExtras.current
    var name by rememberSaveable { mutableStateOf("") }
    val done = { viewModel.change { it.copy(name = name.trim(), welcomed = true) }; onDone() }
    val focus = LocalFocusManager.current
    val news = rememberPermit(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()) { done() }
    Box(Modifier.fillMaxSize().background(extras.hero).halftone(lerp(extras.hero, Inks.Cyan, 0.5f), 18.dp).halftone(lerp(extras.hero, Inks.Yellow, 0.5f), 18.dp, fromRight = false, strength = 0.6f)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        ) {
            Box(Modifier.widthIn(max = 380.dp).clip(MaterialTheme.shapes.extraLarge).background(Color.White).padding(10.dp)) { GuideArt(Guide.CABINET, Modifier.fillMaxWidth()) }
            Text(stringResource(R.string.hub_insurance_desk_one_app), style = MaterialTheme.typography.displaySmall, color = Color.White, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.hub_clients_photos_papers_renewals_remind),
                style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.88f), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp),
            )
            Panel(Modifier.widthIn(max = 420.dp), padding = 14.dp) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hub_what_name)) }, singleLine = true, shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() })
                if (!news.granted) Text(stringResource(R.string.hub_permission_phone_reminds_renewals_jobs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TakeOver(viewModel, name, Modifier.widthIn(max = 420.dp))
            // The keyboard goes away together with this page.
            Button({ focus.clearFocus(); if (news.granted) done() else news.ask() }, Modifier.widthIn(min = 220.dp), colors = ButtonDefaults.buttonColors(containerColor = Inks.Yellow, contentColor = Inks.Key), contentPadding = PaddingValues(horizontal = 36.dp, vertical = 18.dp)) { Text(stringResource(R.string.hub_start), style = MaterialTheme.typography.titleLarge) }
        }
    }
}
