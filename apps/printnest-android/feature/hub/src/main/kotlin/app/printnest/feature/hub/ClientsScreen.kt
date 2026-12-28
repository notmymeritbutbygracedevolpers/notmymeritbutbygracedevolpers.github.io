package app.printnest.feature.hub

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.hub.Client
import app.printnest.core.hub.Clients
import app.printnest.core.hub.Due
import app.printnest.core.hub.Renewals
import app.printnest.core.parts.GuideArt
import app.printnest.core.policy.Suggestion
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.rememberPermit
import app.printnest.hub.data.newId
import app.printnest.hub.data.today
import app.printnest.core.ui.Line as Entry
import app.printnest.core.ui.R as Ui

/** All clients like the folders in a file cabinet: a coloured tab, the photo, the name. The contacts of the phone are searched as well. */
@Composable
fun ClientsScreen(links: HubLinks, padding: PaddingValues, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    var words by rememberSaveable { mutableStateOf("") }
    var making by rememberSaveable { mutableStateOf(false) }
    val contacts = rememberPermit(listOf(Manifest.permission.READ_CONTACTS))
    val state = hub ?: return
    val found = remember(words, state.clients, state.contracts) { Clients.search(words, state.clients, state.contracts) }
    val people by produceState(emptyList<Suggestion>(), words, contacts.granted, state.clients) { value = if (words.length < 2) emptyList() else viewModel.people(words) }
    GoOn(viewModel, work, links.document, links.design)
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabHeader(stringResource(R.string.hub_clients)) { IconButton({ making = true }) { Glyph(Ui.drawable.ic_person_add, label = stringResource(R.string.hub_new_client)) } }
                OutlinedTextField(
                    words, { words = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.hub_name_place_phone_vehicle)) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge, leadingIcon = { Glyph(Ui.drawable.ic_search) },
                    trailingIcon = { if (words.isNotEmpty()) IconButton({ words = "" }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.hub_empty_field)) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
            }
        }
        if (state.clients.isEmpty() && words.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GuideArt(Guide.CABINET, Modifier.fillMaxWidth().heightIn(max = 240.dp))
                Text(stringResource(R.string.hub_file_cabinet), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.hub_every_policy_print_makes_folder), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                BigButton(stringResource(R.string.hub_new_client), { making = true }, icon = Ui.drawable.ic_person_add)
            }
        }
        items(found, key = { it.id }) { c -> Folder(c, state.contracts.filter { it.client == c.id }.minOfOrNull { Renewals.due(it, today()) }, viewModel) { links.go("client/${c.id}") } }
        if (words.length >= 2) {
            item(key = "people-title", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.hub_contacts)) }
            if (!contacts.granted) item(key = "people-ask", span = { GridItemSpan(maxLineSpan) }) {
                Panel(onClick = contacts::ask, padding = 12.dp) { Entry(stringResource(R.string.hub_search_contacts_too), subtitle = if (contacts.blocked) stringResource(R.string.hub_allow_contacts_settings_phone) else stringResource(R.string.hub_they_stay_phone), leading = { Glyph(Ui.drawable.ic_contacts) }) }
            } else if (people.isEmpty()) item(key = "people-none", span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.hub_nobody_else_name_or_number), Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(people.size, key = { "person $it" }, span = { GridItemSpan(maxLineSpan) }) { i ->
                val p = people[i]
                Panel(onClick = { viewModel.fromContact(p.name, p.number) { links.go("client/$it") } }, padding = 8.dp) {
                    Entry(p.name.ifBlank { p.number }, subtitle = p.number, leading = { Face(null, p.name.ifBlank { "?" }, viewModel.files, 42.dp) }, trailing = { Glyph(Ui.drawable.ic_person_add, label = stringResource(R.string.hub_make_folder)) })
                }
            }
        }
    }
    if (making) ClientSheet(Client(newId(), words.takeIf { w -> w.none { it.isDigit() } }.orEmpty()), viewModel, { making = false }) { links.go("client/${it.id}") }
}

/** One folder of the cabinet. The colour of its tab says whether something is due. */
@Composable
private fun Folder(client: Client, due: Due?, viewModel: HubViewModel, onClick: () -> Unit) {
    val tiles = LocalExtras.current.tiles
    val (soft, _) = tiles[(client.name.hashCode() and 0xFFFF) % tiles.size]
    val tab = when (due) { Due.LATE, Due.TODAY -> MaterialTheme.colorScheme.error; Due.WEEK -> Inks.Yellow; else -> soft }
    Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Box(Modifier.offset(x = 14.dp, y = (-12).dp).size(76.dp, 26.dp).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).background(tab))
        Column(
            Modifier.fillMaxWidth().aspectRatio(0.94f).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(role = Role.Button, onClick = onClick).padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            Face(client, client.name, viewModel.files, 78.dp)
            Text(client.name, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            val place = client.place.ifBlank { client.house }.ifBlank { client.phones.firstOrNull().orEmpty() }
            if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Everything that is written on a folder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClientSheet(start: Client, viewModel: HubViewModel, onDismiss: () -> Unit, onSaved: (Client) -> Unit = {}) {
    var name by rememberSaveable { mutableStateOf(start.name) }
    var house by rememberSaveable { mutableStateOf(start.house) }
    var place by rememberSaveable { mutableStateOf(start.place) }
    var pin by rememberSaveable { mutableStateOf(start.pin) }
    var phones by rememberSaveable { mutableStateOf(start.phones.joinToString(", ")) }
    var mail by rememberSaveable { mutableStateOf(start.mail) }
    var birth by remember { mutableStateOf(start.birth) }
    var note by rememberSaveable { mutableStateOf(start.note) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (start.name.isEmpty()) stringResource(R.string.hub_new_client) else stringResource(R.string.hub_change_details), style = MaterialTheme.typography.headlineSmall)
            WordField(stringResource(R.string.hub_name), name, { name = it }, Modifier.fillMaxWidth())
            WordField(stringResource(R.string.hub_phone_numbers_commas), phones, { phones = it }, Modifier.fillMaxWidth(), type = KeyboardType.Phone)
            WordField(stringResource(R.string.hub_house), house, { house = it }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WordField(stringResource(R.string.hub_place), place, { place = it }, Modifier.weight(1.5f))
                WordField(stringResource(R.string.hub_pin_code), pin, { pin = it }, Modifier.weight(1f), type = KeyboardType.Number)
            }
            DayField(stringResource(R.string.hub_birthday), birth, { birth = it }, Modifier.fillMaxWidth())
            WordField(stringResource(R.string.hub_mail), mail, { mail = it }, Modifier.fillMaxWidth(), type = KeyboardType.Email)
            WordField(stringResource(R.string.hub_note), note, { note = it }, Modifier.fillMaxWidth(), lines = 2)
            BigButton(stringResource(R.string.hub_save), {
                val client = start.copy(name = name.trim(), house = house.trim(), place = place.trim(), pin = pin.trim(), mail = mail.trim(), birth = birth, note = note.trim(), phones = phones.split(',', '/', ';', '\n').map { p -> p.filter { it.isDigit() || it == '+' } }.filter { it.length >= 5 }.distinct())
                viewModel.save(client)
                onDismiss()
                onSaved(client)
            }, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), icon = Ui.drawable.ic_check)
        }
    }
}
