package app.printnest.feature.hub

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.hub.BookKind
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Due
import app.printnest.core.hub.Ledgers
import app.printnest.core.hub.Money
import app.printnest.core.hub.Months
import app.printnest.core.hub.Portal
import app.printnest.core.hub.Portals
import app.printnest.core.hub.Reminders
import app.printnest.core.hub.Renewals
import app.printnest.core.hub.Task
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.QuickGrid
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.TileSpec
import app.printnest.core.ui.halftone
import app.printnest.hub.data.HubState
import app.printnest.hub.data.minuteNow
import app.printnest.hub.data.today
import app.printnest.render.OpenFiles
import app.printnest.core.ui.R as Ui

/** Where the pages of the hub can send the user. A page is named by its address in the app. */
class HubLinks(val back: () -> Unit, val go: (String) -> Unit, val document: (String) -> Unit, val design: (String) -> Unit)

/** The first page of the hub: what is due, what is to be done, and a short way to everything else. */
@Composable
fun HubScreen(links: HubLinks, padding: PaddingValues, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    val pdfs = rememberLauncherForActivityResult(OpenFiles()) { if (it.isNotEmpty()) viewModel.addPolicies(it) { made -> links.go("policy/$made") } }
    val state = hub
    GoOn(viewModel, work, links.document, links.design)
    if (state == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val quick = listOf(
        TileSpec(Ui.drawable.ic_policy, stringResource(R.string.hub_policy_pdf), "") { pdfs.launch(OpenFiles.Request(OpenFiles.PDF, downloads = true)) },
        TileSpec(Ui.drawable.ic_person_search, stringResource(R.string.hub_clients), "") { links.go("clients") },
        TileSpec(Ui.drawable.ic_event_repeat, stringResource(R.string.hub_renewals), "") { links.go("renewals") },
        TileSpec(Ui.drawable.ic_checklist, stringResource(R.string.hub_jobs), "") { links.go("jobs") },
        TileSpec(Ui.drawable.ic_badge, stringResource(R.string.hub_rc_aadhaar), "") { links.go("make/idcard") },
        TileSpec(Ui.drawable.ic_document_scanner, stringResource(R.string.hub_scan), "") { links.go("scan") },
        TileSpec(Ui.drawable.ic_calculate, stringResource(R.string.hub_premium), "") { links.go("premium") },
        TileSpec(Ui.drawable.ic_cake, stringResource(R.string.hub_age), "") { links.go("age") },
    )
    LazyVerticalGrid(
        GridCells.Adaptive(320.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        wide("top") {
            TabHeader(greeting() + if (settings.name.isBlank()) "" else ", ${settings.name}") {
                Row {
                    if (syncing) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) } else IconButton({ if (settings.sheet.isEmpty() || settings.syncTrouble.isNotEmpty()) links.go("sheet") else viewModel.syncNow() }) {
                        Glyph(if (settings.sheet.isEmpty()) Ui.drawable.ic_cloud_upload else if (settings.syncTrouble.isNotEmpty()) Ui.drawable.ic_cloud_sync else Ui.drawable.ic_cloud_done, tint = if (settings.syncTrouble.isEmpty()) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.error, label = stringResource(R.string.hub_google_sheet))
                    }
                    IconButton({ links.go("hubsettings") }) { Glyph(Ui.drawable.ic_settings, label = stringResource(R.string.hub_settings)) }
                }
            }
        }
        wide("hero") { Hero(state, links) }
        wide("quick") { QuickGrid(quick) }
        renewals(state, viewModel, links)
        jobs(state, viewModel, links)
        wide("money") { Income(state, links) }
        wide("portals-title") { Head(stringResource(R.string.hub_portals_recharge), stringResource(R.string.hub_all)) { links.go("portals") } }
        wide("portals") { PortalStrip(links) }
        if (state.clients.isNotEmpty()) {
            wide("clients-title") { Head(stringResource(R.string.hub_clients), stringResource(R.string.hub_all)) { links.go("clients") } }
            wide("clients") { ClientStrip(state, viewModel, links) }
        }
        wide("tools-title") { SectionTitle(stringResource(R.string.hub_more)) }
        wide("tools") {
            QuickGrid(
                listOf(
                    TileSpec(Ui.drawable.ic_zoom_in, stringResource(R.string.hub_magnifier), "") { links.go("magnifier") }, TileSpec(Ui.drawable.ic_school, stringResource(R.string.hub_campus_print), "") { links.go("campus") },
                    TileSpec(Ui.drawable.ic_widgets, stringResource(R.string.hub_widgets), "") { links.go("widgets") }, TileSpec(Ui.drawable.ic_computer, stringResource(R.string.hub_computer), "") { links.go("sheet") },
                ),
            )
        }
    }
}

private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun greeting(): String = minuteNow().let { m -> if (m < 12 * 60) stringResource(R.string.hub_good_morning) else if (m < 17 * 60) stringResource(R.string.hub_good_afternoon) else stringResource(R.string.hub_good_evening) }

@Composable
internal fun Head(title: String, action: String, onClick: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    SectionTitle(title, Modifier.weight(1f))
    TextButton(onClick) { Text(action) }
}

/** The renewals in three numbers, and who is next. */
@Composable
private fun Hero(state: HubState, links: HubLinks) {
    val extras = LocalExtras.current
    val now = today()
    val groups = Renewals.groups(state.contracts, now)
    fun count(vararg due: Due) = due.sumOf { groups[it].orEmpty().size }
    val next = groups[Due.TODAY].orEmpty().ifEmpty { groups[Due.WEEK].orEmpty() }.ifEmpty { groups[Due.MONTH].orEmpty() }.firstOrNull()
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(extras.hero).halftone(lerp(extras.hero, Inks.Cyan, 0.5f)).clickable(role = Role.Button) { links.go("renewals") }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(6.dp)) { GuideArt(Guide.RENEW, Modifier.size(104.dp, 65.dp)) }
            Column(Modifier.weight(1f)) {
                val today = count(Due.TODAY)
                Text(if (today > 0) stringResource(R.string.hub_ends_today, today) else if (count(Due.WEEK) > 0) stringResource(R.string.hub_renewals_week) else stringResource(R.string.hub_all_time), style = MaterialTheme.typography.headlineSmall, color = extras.onHero, fontWeight = FontWeight.Bold)
                Text(if (next == null) stringResource(R.string.hub_policies_print_or_add_show) else "${next.name.ifBlank { next.about }} \u00b7 ${Renewals.words(next, now)}", style = MaterialTheme.typography.bodyMedium, color = extras.onHero.copy(alpha = 0.88f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Count(count(Due.LATE), stringResource(R.string.hub_ended), Color(0xFFFF8A80), Modifier.weight(1f))
            Count(count(Due.TODAY, Due.WEEK), stringResource(R.string.hub_7_days), Inks.Yellow, Modifier.weight(1f))
            Count(count(Due.MONTH), stringResource(R.string.hub_30_days), Color(0xFF8FE3FF), Modifier.weight(1f))
            Count(Reminders.due(state.tasks, now).size, stringResource(R.string.hub_jobs_2), Color(0xFFA5F0C8), Modifier.weight(1f))
        }
    }
}

@Composable
private fun Count(number: Int, name: String, color: Color, modifier: Modifier) = Column(modifier.clip(MaterialTheme.shapes.large).background(LocalExtras.current.heroSoft).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text("$number", style = MaterialTheme.typography.headlineMedium, color = color, fontWeight = FontWeight.Bold)
    Text(name, style = MaterialTheme.typography.labelMedium, color = LocalExtras.current.onHero.copy(alpha = 0.85f), maxLines = 1)
}

private fun LazyGridScope.renewals(state: HubState, viewModel: HubViewModel, links: HubLinks) {
    val open = Renewals.open(state.contracts, today()).filter { Renewals.due(it, today()) != Due.LATER }.sortedBy { c -> Renewals.left(c, today())?.let { if (it < 0) FAR - it else it } ?: (FAR * 2) }.take(5)
    if (open.isEmpty()) return
    wide("renew-title") { Head(stringResource(R.string.hub_next_renewals), stringResource(R.string.hub_all)) { links.go("renewals") } }
    items(open.size, key = { "renew ${open[it].id}" }) { i -> RenewalRow(open[i], state, viewModel, links) }
}

/** One policy that has to be renewed, with the way to WhatsApp at its end. */
@Composable
internal fun RenewalRow(contract: Contract, state: HubState, viewModel: HubViewModel, links: HubLinks) = Panel(onClick = { links.go("policy/${contract.id}") }, padding = 10.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DaysLeft(contract)
        Column(Modifier.weight(1f)) {
            Text(contract.name.ifBlank { contract.about }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(contract.about.takeIf { contract.name.isNotBlank() }.orEmpty(), contract.insurer, if (contract.amount > 0) Money.rupees(contract.amount) else "").filter { it.isNotBlank() }.distinct().joinToString(" \u00b7 "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (contract.stage.label.isNotEmpty() && contract.told != null) Text(stringResource(R.string.hub_told, contract.told?.words().orEmpty()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        state.client(contract.client)?.takeIf { it.photo.isNotEmpty() }?.let { Face(it, it.name, viewModel.files, 40.dp) }
        IconButton({ links.go("remind/${contract.id}") }) { Glyph(Ui.drawable.ic_chat, tint = Inks.Green, label = stringResource(R.string.hub_remind_whatsapp, contract.name)) }
    }
}

private fun LazyGridScope.jobs(state: HubState, viewModel: HubViewModel, links: HubLinks) {
    val open = Reminders.open(state.tasks).take(4)
    wide("jobs-title") { Head(stringResource(R.string.hub_do), if (open.isEmpty()) stringResource(R.string.hub_add) else stringResource(R.string.hub_all)) { links.go("jobs") } }
    if (open.isEmpty()) wide("jobs-none") { Panel(padding = 12.dp, onClick = { links.go("jobs") }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { GuideArt(Guide.JOBS, Modifier.size(96.dp, 60.dp), moving = false); Text(stringResource(R.string.hub_nothing_open_note_call_visit), Modifier.weight(1f)) } } }
    items(open.size, key = { "job ${open[it].id}" }) { i -> JobRow(open[i], state, viewModel) { links.go("jobs") } }
}

/** One job with its box to tick. */
@Composable
internal fun JobRow(task: Task, state: HubState, viewModel: HubViewModel, onClick: () -> Unit) = Panel(onClick = onClick, padding = 6.dp) {
    val late = !task.done && task.day?.let { it < today() } == true
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ viewModel.tick(task) }) { Glyph(if (task.done) Ui.drawable.ic_check_circle_fill else Ui.drawable.ic_circle, tint = if (task.done) Inks.Green else MaterialTheme.colorScheme.outline, size = 28.dp, label = if (task.done) stringResource(R.string.hub_open_again) else stringResource(R.string.hub_done_2)) }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(task.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val time = if (task.minute < 0) "" else "%02d:%02d".format(task.minute / 60, task.minute % 60)
            val words = listOf(task.day?.let { if (it == today()) stringResource(R.string.hub_today_2) else it.words() }.orEmpty(), time, state.client(task.client)?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
            if (words.isNotEmpty()) Text(words, style = MaterialTheme.typography.bodyMedium, color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** What has come in this month, and what is not paid yet. */
@Composable
private fun Income(state: HubState, links: HubLinks) {
    val book = state.books.firstOrNull { it.kind == BookKind.REGISTER } ?: return
    val month = Months.of(today())
    val totals = Ledgers.totals(Ledgers.page(state.lines, book.id, month))
    Panel(onClick = { links.go("book/${book.id}") }, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${book.title}, ${month.title}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.rupees(totals.income), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.hub_lines_not_paid, totals.count, totals.open), style = MaterialTheme.typography.bodyMedium, color = if (totals.open > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GuideArt(Guide.LEDGER, Modifier.size(110.dp, 69.dp), moving = false)
        }
        Bars(Ledgers.year(state.lines, book.id, month).takeLast(6).map { (m, t) -> m.title.take(3) to t.income })
        BigButton(stringResource(R.string.hub_write_line), { links.go("line/${book.id}") }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_edit_note, tonal = true)
    }
}

@Composable
private fun PortalStrip(links: HubLinks) = LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    items(Portals.ALL, key = { it.id }) { p ->
        Column(Modifier.width(84.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { links.go("portal/${p.id}") }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PortalSign(p, 58.dp)
            Text(p.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The sign of a portal: its letters on its own colour. The real signs belong to the insurers, so they are not shown here. */
@Composable
internal fun PortalSign(portal: Portal, size: androidx.compose.ui.unit.Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(Color(portal.color)), contentAlignment = Alignment.Center) {
    val letters = when (portal.id) { "ubportal" -> "UB"; "cd" -> "CD"; "pd" -> "PD"; "lic" -> "LIC"; "licdigital" -> "LIC"; "hitpa" -> "HI"; "parivahan" -> "RTO"; "newindia" -> "NIA"; "inspection" -> "8\u00d7"; "atom" -> "\u2605"; "star" -> "\u2606"; else -> portal.title.take(2) }
    Text(letters, color = Color.White, fontWeight = FontWeight.Bold, style = if (letters.length > 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, maxLines = 1)
}

@Composable
private fun ClientStrip(state: HubState, viewModel: HubViewModel, links: HubLinks) = LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    items(state.clients.sortedByDescending { it.changed }.take(12), key = { it.id }) { c ->
        Column(Modifier.width(78.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { links.go("client/${c.id}") }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Face(c, c.name, viewModel.files, 58.dp, Modifier.clip(CircleShape))
            Text(c.name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val FAR = 10_000
