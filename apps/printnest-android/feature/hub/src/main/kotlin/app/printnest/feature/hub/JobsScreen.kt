package app.printnest.feature.hub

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.hub.Every
import app.printnest.core.hub.Reminders
import app.printnest.core.hub.Task
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.hub.data.HubState
import app.printnest.hub.data.newId
import app.printnest.hub.data.today
import app.printnest.core.ui.R as Ui

/** What is to be done. Late things first, then today, then what comes, and at the end what is done. */
@Composable
fun JobsScreen(links: HubLinks, adding: Boolean, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Task?>(null) }
    var begun by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (adding && !begun) { begun = true; editing = Task(newId(), "") } }
    val now = today()
    Scaffold(topBar = { TopBar(stringResource(R.string.hub_do), links.back) { IconButton({ editing = Task(newId(), "") }) { Glyph(Ui.drawable.ic_add, label = stringResource(R.string.hub_new_job)) } } }, containerColor = MaterialTheme.colorScheme.background) { inside ->
        val state = hub
        if (state == null) return@Scaffold Box(Modifier.fillMaxSize().padding(inside), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        val open = Reminders.open(state.tasks)
        val groups = listOf(
            stringResource(R.string.hub_late) to open.filter { t -> t.day?.let { it < now } == true }, stringResource(R.string.hub_today) to open.filter { it.day == now }, stringResource(R.string.hub_later) to open.filter { t -> t.day?.let { it > now } == true },
            stringResource(R.string.hub_without_day) to open.filter { it.day == null }, stringResource(R.string.hub_done) to state.tasks.filter { it.done }.sortedByDescending { it.changed }.take(30),
        ).filter { it.second.isNotEmpty() }
        LazyVerticalGrid(GridCells.Adaptive(320.dp), Modifier.fillMaxSize().padding(inside), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (groups.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GuideArt(Guide.JOBS, Modifier.fillMaxWidth().heightIn(max = 240.dp))
                    Text(stringResource(R.string.hub_note_what_must_not_forget), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    BigButton(stringResource(R.string.hub_new_job), { editing = Task(newId(), "") }, icon = Ui.drawable.ic_add)
                }
            }
            groups.forEach { (name, list) ->
                item(key = "title $name", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(name) }
                items(list, key = { it.id }) { t -> JobRow(t, state, viewModel) { editing = t } }
            }
        }
        editing?.let { JobSheet(it, state, viewModel) { editing = null } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JobSheet(start: Task, state: HubState, viewModel: HubViewModel, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(start) }
    val now = today()
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (start.title.isEmpty()) stringResource(R.string.hub_new_job) else stringResource(R.string.hub_job), style = MaterialTheme.typography.headlineSmall)
            WordField(stringResource(R.string.hub_what_done), t.title, { t = t.copy(title = it) }, Modifier.fillMaxWidth())
            if (start.title.isEmpty()) ToolRow { IDEAS.forEach { i -> Pill(i, t.title == i) { t = t.copy(title = i) } } }
            ToolRow {
                Pill(stringResource(R.string.hub_today), t.day == now) { t = t.copy(day = now) }
                Pill(stringResource(R.string.hub_tomorrow), t.day == now.plusDays(1)) { t = t.copy(day = now.plusDays(1)) }
                Pill(stringResource(R.string.hub_week), t.day == now.plusDays(7)) { t = t.copy(day = now.plusDays(7)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DayField(stringResource(R.string.hub_day_2), t.day, { t = t.copy(day = it, minute = if (it == null) -1 else t.minute) }, Modifier.weight(1.2f))
                TimeField(stringResource(R.string.hub_time), t.minute, { t = t.copy(minute = it, day = t.day ?: if (it >= 0) now else null) }, Modifier.weight(1f))
            }
            Pills(Every.entries, t.every, { e -> t = t.copy(every = e, day = t.day ?: if (e != Every.ONCE) now else null) }, { it.label })
            state.client(t.client)?.let { c -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Face(c, c.name, viewModel.files, 36.dp); Text(c.name, Modifier.weight(1f)); IconButton({ t = t.copy(client = "") }) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.hub_without_client)) } } }
            WordField(stringResource(R.string.hub_note), t.note, { t = t.copy(note = it) }, Modifier.fillMaxWidth(), lines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.tasks.any { it.id == start.id }) BigButton(stringResource(R.string.hub_delete_2), { viewModel.remove(start); onDismiss() }, Modifier.weight(1f), icon = Ui.drawable.ic_delete, tonal = true)
                BigButton(stringResource(R.string.hub_save), { viewModel.save(t.copy(title = t.title.trim())); onDismiss() }, Modifier.weight(1f), enabled = t.title.isNotBlank(), icon = Ui.drawable.ic_check)
            }
        }
    }
}

private val IDEAS = listOf("CD recharge", "PD deposit", "Vehicle inspection", "Post the covers", "Collect the premium", "Call the customer", "Bank")
