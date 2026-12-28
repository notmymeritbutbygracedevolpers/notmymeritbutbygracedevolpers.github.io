package app.printnest.feature.hub

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Due
import app.printnest.core.hub.Found
import app.printnest.core.hub.Money
import app.printnest.core.hub.Portals
import app.printnest.core.hub.Renewals
import app.printnest.core.hub.Source
import app.printnest.core.hub.Stage
import app.printnest.core.parts.GuideArt
import app.printnest.core.policy.Tongue
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.hub.data.HubState
import app.printnest.hub.data.newId
import app.printnest.hub.data.today
import app.printnest.render.OpenFiles
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.Line as Entry
import app.printnest.core.ui.R as Ui

/** All policies that have to be renewed, the most urgent ones first. */
@Composable
fun RenewalsScreen(links: HubLinks, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    var words by rememberSaveable { mutableStateOf("") }
    var all by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var making by remember { mutableStateOf<Contract?>(null) }
    var found by remember { mutableStateOf<List<Found>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pdfs = rememberLauncherForActivityResult(OpenFiles()) { if (it.isNotEmpty()) viewModel.addPolicies(it) { made -> links.go("policy/$made") } }
    val lists = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) scope.launch { found = withContext(Dispatchers.IO) { try { ListFile.read(context, uri) } catch (_: IOException) { emptyList() } } } }
    GoOn(viewModel, work, links.document, links.design)
    val now = today()
    Scaffold(
        topBar = { TopBar(stringResource(R.string.hub_renewals), links.back) { IconButton({ adding = true }) { Glyph(Ui.drawable.ic_add, label = stringResource(R.string.hub_add_policies)) } } }, containerColor = MaterialTheme.colorScheme.background,
    ) { inside ->
        val state = hub
        if (state == null) return@Scaffold Box(Modifier.fillMaxSize().padding(inside), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        val typed = words.lowercase().split(' ').filter { it.isNotBlank() }
        fun fits(c: Contract): Boolean = "${c.name} ${c.vehicle} ${c.vehicle.replace("-", "")} ${c.number} ${c.insurer} ${c.type} ${c.phone}".lowercase().let { t -> typed.all { it in t } }
        val groups = if (all) state.contracts.filter(::fits).sortedByDescending { it.end }.groupBy { it.stage.label } else Renewals.groups(state.contracts.filter(::fits), now).mapKeys { it.key.label }
        LazyVerticalGrid(GridCells.Adaptive(320.dp), Modifier.fillMaxSize().padding(inside), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(words, { words = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.hub_name_vehicle_policy_number)) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge, leadingIcon = { Glyph(Ui.drawable.ic_search) })
                    ToolRow {
                        Pill(stringResource(R.string.hub_renew_2), !all) { all = false }
                        Pill(stringResource(R.string.hub_all_policies), all) { all = true }
                    }
                }
            }
            if (groups.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GuideArt(Guide.RENEW, Modifier.fillMaxWidth().heightIn(max = 220.dp))
                    Text(if (typed.isEmpty()) stringResource(R.string.hub_no_renewals_yet_every_policy) else stringResource(R.string.hub_nothing_fits_these_words), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    BigButton(stringResource(R.string.hub_add_policies), { adding = true }, icon = Ui.drawable.ic_add)
                }
            }
            groups.forEach { (name, list) ->
                item(key = "title $name", span = { GridItemSpan(maxLineSpan) }) { SectionTitle("$name  ${list.size}") }
                items(list, key = { it.id }) { RenewalRow(it, state, viewModel, links) }
            }
        }
        if (adding) AddSheet({ adding = false }, onPdf = { adding = false; pdfs.launch(OpenFiles.Request(OpenFiles.PDF, downloads = true)) }, onList = { adding = false; lists.launch(arrayOf("text/*", "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream")) }, onHand = { adding = false; making = Contract(newId(), name = "") }, onPortal = { adding = false; links.go("portals") })
        making?.let { c -> ContractSheet(c, viewModel, { making = null }) { links.go("policy/${it.id}") } }
        found?.let { FoundSheet(it, Source.LIST, viewModel) { found = null } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(onDismiss: () -> Unit, onPdf: () -> Unit, onList: () -> Unit, onHand: () -> Unit, onPortal: () -> Unit) = ModalBottomSheet(onDismiss) {
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.hub_add_policies), style = MaterialTheme.typography.headlineSmall)
        Entry(stringResource(R.string.hub_from_policy_pdfs), subtitle = stringResource(R.string.hub_one_or_many_at_once), leading = { Glyph(Ui.drawable.ic_picture_as_pdf) }, onClick = onPdf)
        Entry(stringResource(R.string.hub_from_portal), subtitle = stringResource(R.string.hub_open_list_renewals_there_tap), leading = { Glyph(Ui.drawable.ic_language) }, onClick = onPortal)
        Entry(stringResource(R.string.hub_from_list), subtitle = stringResource(R.string.hub_excel_or_csv_such_as), leading = { Glyph(Ui.drawable.ic_table_chart) }, onClick = onList)
        Entry(stringResource(R.string.hub_by_hand), leading = { Glyph(Ui.drawable.ic_edit) }, onClick = onHand)
    }
}

/** What was found in a list or on a page. The user looks at it before it is taken over. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FoundSheet(found: List<Found>, source: Source, viewModel: HubViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var out by remember { mutableStateOf(emptySet<Int>()) }
    var said by remember { mutableStateOf("") }
    val done = stringResource(R.string.hub_new_known_already)
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (found.isEmpty()) stringResource(R.string.hub_no_policies_found) else if (found.size == 1) stringResource(R.string.hub_1_policy_found) else stringResource(R.string.hub_policies_found, found.size), style = MaterialTheme.typography.headlineSmall)
            if (said.isNotEmpty()) {
                Note(said, icon = Ui.drawable.ic_check_circle)
                BigButton(stringResource(R.string.hub_done), onDismiss, Modifier.fillMaxWidth())
                return@Column
            }
            if (found.isEmpty()) {
                Text(stringResource(R.string.hub_policy_recognised_by_its_last))
                BigButton(stringResource(R.string.hub_ok), onDismiss, Modifier.fillMaxWidth())
                return@Column
            }
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                found.take(MOST_SHOWN).forEachIndexed { i, f ->
                    Panel(onClick = { out = if (i in out) out - i else out + i }, padding = 8.dp) {
                        Entry(
                            f.name.ifBlank { f.vehicle.ifBlank { f.number } }, subtitle = listOf(f.vehicle.takeIf { f.name.isNotBlank() }.orEmpty(), f.end?.let { stringResource(R.string.hub_until, it.words()) }.orEmpty(), if (f.amount > 0) Money.rupees(f.amount) else "").filter { it.isNotBlank() }.joinToString(" \u00b7 "),
                            leading = { Glyph(if (i in out) Ui.drawable.ic_circle else Ui.drawable.ic_check_circle_fill, tint = if (i in out) MaterialTheme.colorScheme.outline else app.printnest.core.ui.Inks.Green) },
                        )
                    }
                }
                if (found.size > MOST_SHOWN) Text(stringResource(R.string.hub_more_2, found.size - MOST_SHOWN), Modifier.padding(8.dp))
            }
            val count = found.size - out.size
            BigButton(if (count == 1) stringResource(R.string.hub_take_over_1_policy) else stringResource(R.string.hub_take_over_policies, count), { scope.launch { app.printnest.core.ui.Mishaps.guard { viewModel.takeOver(found.filterIndexed { i, _ -> i !in out }, source) }?.let { said = done.format(it.fresh, it.known) } } }, Modifier.fillMaxWidth(), enabled = count > 0, icon = Ui.drawable.ic_check)
        }
    }
}

/** One policy: what is known about it, how far its renewal is, and everything that can be done. With [reminding] the message opens at once. */
@Composable
fun PolicyScreen(links: HubLinks, reminding: Boolean, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    val state = hub
    val contract = state?.contract(viewModel.id)
    var editing by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf(reminding) }
    var menu by remember { mutableStateOf(false) }
    GoOn(viewModel, work, links.document, links.design)
    Scaffold(
        topBar = {
            TopBar(contract?.name?.ifBlank { contract.about }.orEmpty(), links.back) {
                IconButton({ editing = true }) { Glyph(Ui.drawable.ic_edit, label = stringResource(R.string.hub_change_details)) }
                IconButton({ menu = true }) { Glyph(Ui.drawable.ic_more_vert, label = stringResource(R.string.hub_more)) }
                DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) { DropdownMenuItem({ Text(stringResource(R.string.hub_delete_2)) }, { menu = false; leaving = true }, leadingIcon = { Glyph(Ui.drawable.ic_delete) }) }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inside ->
        if (state == null || contract == null) {
            Box(Modifier.fillMaxSize().padding(inside), contentAlignment = Alignment.Center) { if (state == null) CircularProgressIndicator() else Text(stringResource(R.string.hub_policy_was_deleted)) }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(inside).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DaysLeft(contract)
                    Column(Modifier.weight(1f)) {
                        Text(contract.about.ifBlank { stringResource(R.string.hub_policy) }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(Renewals.words(contract, today()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (contract.amount > 0) Amount(contract.amount)
                }
                for ((label, value) in listOf(stringResource(R.string.hub_insurer) to contract.insurer, stringResource(R.string.hub_kind) to contract.type, stringResource(R.string.hub_policy_number) to contract.number, stringResource(R.string.hub_from) to contract.start?.words().orEmpty(), stringResource(R.string.hub_until_2) to contract.end?.words().orEmpty(), stringResource(R.string.hub_phone) to contract.phone, stringResource(R.string.hub_note) to contract.note)) {
                    if (value.isNotBlank()) Row { Text(label, Modifier.weight(0.42f), color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, Modifier.weight(0.58f), fontWeight = FontWeight.Medium) }
                }
            }
            Text(stringResource(R.string.hub_how_far_renewal), style = MaterialTheme.typography.titleMedium)
            Pills(Stage.entries, contract.stage, { viewModel.mark(contract, it) }, { it.label })
            BigButton(stringResource(R.string.hub_remind_whatsapp_2), { writing = true }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_chat)
            val paper = state.papers.firstOrNull { it.file == contract.paper && contract.paper.isNotEmpty() }
            if (paper != null) BigButton(stringResource(R.string.hub_print_or_send_policy), { viewModel.printPapers(listOf(paper)) }, Modifier.fillMaxWidth(), enabled = !work.busy, icon = Ui.drawable.ic_print, tonal = true)
            Panel(padding = 8.dp) {
                state.client(contract.client)?.let { c -> Entry(c.name, subtitle = stringResource(R.string.hub_folder_customer), leading = { Face(c, c.name, viewModel.files, 42.dp) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { links.go("client/${c.id}") }) }
                if (contract.phone.isNotEmpty()) Entry(stringResource(R.string.hub_call, contract.phone), leading = { Glyph(Ui.drawable.ic_call) }, onClick = { viewModel.call(contract.phone) })
                Portals.ALL.filter { it.insurer.isNotEmpty() && it.insurer == contract.insurer && !it.isApp }.take(2).forEach { p -> Entry(p.title, subtitle = p.about, leading = { PortalSign(p, 42.dp) }, trailing = { Glyph(Ui.drawable.ic_chevron_right) }, onClick = { links.go("portal/${p.id}") }) }
            }
            if (contract.end != null) {
                Text(stringResource(R.string.hub_into_my_calendar_so_many), style = MaterialTheme.typography.titleMedium)
                ToolRow { listOf(30, 15, 7, 1).forEach { d -> Pill("$d", false, icon = Ui.drawable.ic_event_note) { viewModel.calendar(contract, d) } } }
            }
        }
        if (editing) ContractSheet(contract, viewModel, { editing = false })
        if (leaving) AskFirst(stringResource(R.string.hub_delete_policy), stringResource(R.string.hub_taken_off_list_renewals_pdf), stringResource(R.string.hub_delete_2), { leaving = false }) { viewModel.remove(contract); links.back() }
        if (writing) RemindSheet(contract, state, viewModel) { writing = false }
    }
}

/** The words that ask a customer to renew. They can be changed before the chat opens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindSheet(contract: Contract, state: HubState, viewModel: HubViewModel, onDismiss: () -> Unit) {
    val known by viewModel.style.collectAsStateWithLifecycle()
    val style = known ?: return
    val numbers = (listOf(contract.phone) + state.client(contract.client)?.phones.orEmpty()).filter { it.isNotBlank() }.distinctBy { it.takeLast(10) }
    var number by rememberSaveable { mutableStateOf(numbers.firstOrNull().orEmpty()) }
    var own by rememberSaveable { mutableStateOf<String?>(null) }
    var app by remember { mutableStateOf(viewModel.whatsApps.firstOrNull()) }
    val text = own ?: viewModel.words(contract, style)
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.hub_remind_whatsapp_2), style = MaterialTheme.typography.headlineSmall)
            if (viewModel.whatsApps.size > 1) Pills(viewModel.whatsApps, app ?: viewModel.whatsApps.first(), { app = it }, { it.label })
            if (numbers.size > 1) {
                Text(stringResource(R.string.hub_which_number), style = MaterialTheme.typography.labelLarge)
                Pills(numbers, number, { number = it }, { it })
            } else WordField(stringResource(R.string.hub_phone_number), number, { number = it }, Modifier.fillMaxWidth(), type = KeyboardType.Phone)
            OutlinedTextField(text, { own = it }, Modifier.fillMaxWidth().heightIn(max = 280.dp), label = { Text(stringResource(R.string.hub_words_customer)) }, shape = MaterialTheme.shapes.large)
            ToolRow {
                Pill(Tongue.ENGLISH.label, !style.malayalam) { own = null; viewModel.setStyle(style.copy(malayalam = false)) }
                Pill(Tongue.MALAYALAM.label, style.malayalam) { own = null; viewModel.setStyle(style.copy(malayalam = true)) }
            }
            val chosen = app
            if (chosen == null) Note(stringResource(R.string.hub_whatsapp_not_phone), warning = true)
            val open = {
                chosen?.let { viewModel.remind(contract, it, number, text) }
                onDismiss()
            }
            BigButton(stringResource(R.string.hub_open_chat), open, Modifier.fillMaxWidth(), enabled = chosen != null, icon = Ui.drawable.ic_chat)
        }
    }
}

/** Everything that is known about a policy, to be typed or put right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContractSheet(start: Contract, viewModel: HubViewModel, onDismiss: () -> Unit, onSaved: (Contract) -> Unit = {}) {
    var c by remember { mutableStateOf(start) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.hub_policy), style = MaterialTheme.typography.headlineSmall)
            WordField(stringResource(R.string.hub_name), c.name, { c = c.copy(name = it) }, Modifier.fillMaxWidth())
            WordField(stringResource(R.string.hub_phone_number), c.phone, { c = c.copy(phone = it) }, Modifier.fillMaxWidth(), type = KeyboardType.Phone)
            DayField(stringResource(R.string.hub_last_day_policy), c.end, { c = c.copy(end = it) }, Modifier.fillMaxWidth())
            WordField(stringResource(R.string.hub_vehicle_number), c.vehicle, { c = c.copy(vehicle = it.uppercase()) }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WordField(stringResource(R.string.hub_kind), c.type, { c = c.copy(type = it) }, Modifier.weight(1f))
                MoneyField(stringResource(R.string.hub_amount), c.amount, { c = c.copy(amount = it) }, Modifier.weight(1f))
            }
            ToolRow { listOf("Car", "Bike", "Goods vehicle", "Health", "Life", "Fire", "Accident").forEach { t -> Pill(t, c.type == t) { c = c.copy(type = t) } } }
            WordField(stringResource(R.string.hub_insurer), c.insurer, { c = c.copy(insurer = it) }, Modifier.fillMaxWidth())
            ToolRow { Portals.ALL.map { it.insurer }.filter { it.isNotEmpty() }.distinct().forEach { t -> Pill(t, c.insurer == t) { c = c.copy(insurer = t) } } }
            WordField(stringResource(R.string.hub_policy_number), c.number, { c = c.copy(number = it) }, Modifier.fillMaxWidth())
            WordField(stringResource(R.string.hub_note), c.note, { c = c.copy(note = it) }, Modifier.fillMaxWidth(), lines = 2)
            BigButton(stringResource(R.string.hub_save), { viewModel.save(c); onDismiss(); onSaved(c) }, Modifier.fillMaxWidth(), enabled = c.name.isNotBlank() || c.vehicle.isNotBlank(), icon = Ui.drawable.ic_check)
        }
    }
}

internal val Due.urgent: Boolean get() = this == Due.LATE || this == Due.TODAY
private const val MOST_SHOWN = 60
