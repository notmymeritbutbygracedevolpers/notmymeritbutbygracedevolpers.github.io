package app.printnest.feature.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.design.Guide
import app.printnest.core.hub.Hosts
import app.printnest.core.hub.Portal
import app.printnest.core.hub.Portals
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.start
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.ToolRow
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.Logins
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

@HiltViewModel
class PortalsViewModel @Inject constructor(private val logins: Logins, private val prefs: HubPrefs) : ViewModel(Mishaps.scope()) {
    private val _hosts = MutableStateFlow<Set<String>>(emptySet())

    /** The computers for which the phone keeps a login. */
    val hosts: StateFlow<Set<String>> = _hosts.asStateFlow()

    /** Pages that the user has added. */
    val own: StateFlow<List<Portal>> = prefs.pages.map { Portals.own(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun add(title: String, address: String) {
        viewModelScope.launch { prefs.setPages(Portals.words(Portals.own(prefs.pages.first() + "\n$title\t$address"))) }
    }

    fun drop(portal: Portal) {
        viewModelScope.launch { prefs.setPages(Portals.words(own.value - portal)) }
    }

    fun look() {
        viewModelScope.launch { _hosts.value = logins.hosts() }
    }

    fun forget(host: String) {
        viewModelScope.launch { logins.forget(host); _hosts.value = logins.hosts() }
    }
}

/** Opens the app of a portal, or its page in the store when it is not on this phone. */
internal fun Context.openApp(portal: Portal) = start(packageManager.getLaunchIntentForPackage(portal.app) ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${portal.app}")))

internal fun Context.hasApp(portal: Portal): Boolean = portal.app.isNotEmpty() && packageManager.getLaunchIntentForPackage(portal.app) != null

/** All portals and apps in one place. */
@Composable
fun PortalsScreen(links: HubLinks, padding: PaddingValues, viewModel: PortalsViewModel = hiltViewModel()) {
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var forgetting by remember { mutableStateOf<Portal?>(null) }
    var leaving by remember { mutableStateOf<Portal?>(null) }
    var adding by remember { mutableStateOf(false) }
    val own by viewModel.own.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.look() }
    val (webs, apps) = Portals.ALL.partition { !it.isApp }
    LazyVerticalGrid(
        GridCells.Adaptive(320.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabHeader(stringResource(R.string.hub_portals)) { IconButton({ adding = true }) { Glyph(Ui.drawable.ic_add, label = stringResource(R.string.hub_add_page)) } }
                Panel(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        GuideArt(Guide.KEYS, Modifier.size(120.dp, 75.dp))
                        Text(stringResource(R.string.hub_sign_once_login_kept_locked), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        items(webs + own, key = { it.id }) { p ->
            Panel(onClick = { links.go("portal/${p.id}") }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PortalSign(p, 52.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(p.about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (p in own) IconButton({ leaving = p }) { Glyph(Ui.drawable.ic_delete, label = stringResource(R.string.hub_take_off_list_2, p.title)) }
                    if (p.host in hosts) IconButton({ forgetting = p }) { Glyph(Ui.drawable.ic_key, tint = MaterialTheme.colorScheme.primary, label = stringResource(R.string.hub_login_kept_tap_forget)) }
                }
                val installed by produceState(false, p.app) { value = context.hasApp(p) }
                if (p.shortcuts.isNotEmpty() || installed) ToolRow {
                    p.shortcuts.forEachIndexed { i, s -> Pill(s.title, false, icon = Ui.drawable.ic_event_repeat) { links.go("portal/${p.id},$i") } }
                    if (installed) Pill(stringResource(R.string.hub_open_app), false, icon = Ui.drawable.ic_open_in_new) { context.openApp(p) }
                }
            }
        }
        item(key = "apps", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.hub_apps)) }
        items(apps, key = { it.id }) { p ->
            val installed by produceState(true, p.app) { value = context.hasApp(p) }
            Panel(onClick = { context.openApp(p) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PortalSign(p, 52.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (installed) p.about else stringResource(R.string.hub_not_phone_tap_find_store), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Glyph(if (installed) Ui.drawable.ic_open_in_new else Ui.drawable.ic_download)
                }
                if (p.steps.isNotEmpty()) Text(p.steps.joinToString("  \u203a  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    forgetting?.let { p -> AskFirst(stringResource(R.string.hub_forget_login_2, p.title), stringResource(R.string.hub_type_once_more_next_time), stringResource(R.string.hub_forget), { forgetting = null }) { viewModel.forget(p.host) } }
    leaving?.let { p -> AskFirst(stringResource(R.string.hub_take_off_list_3, p.title), stringResource(R.string.hub_only_shortcut_goes_page_itself), stringResource(R.string.hub_take_off), { leaving = null }) { viewModel.drop(p) } }
    if (adding) AddPage({ adding = false }, viewModel::add)
}

/** Any page that is needed often: a bank, an insurer, the RTO. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPage(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) = ModalBottomSheet(onDismiss) {
    var title by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    val full = address.trim().let { if (it.isEmpty() || "://" in it) it else "https://$it" }
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.hub_add_page), style = MaterialTheme.typography.headlineSmall)
        WordField(stringResource(R.string.hub_name), title, { title = it }, Modifier.fillMaxWidth())
        WordField(stringResource(R.string.hub_address), address, { address = it }, Modifier.fillMaxWidth(), type = KeyboardType.Uri)
        BigButton(stringResource(R.string.hub_add), { onAdd(title.trim(), full); onDismiss() }, Modifier.fillMaxWidth(), enabled = full.startsWith("https://") && Hosts.of(full).contains('.'), icon = Ui.drawable.ic_check)
    }
}
