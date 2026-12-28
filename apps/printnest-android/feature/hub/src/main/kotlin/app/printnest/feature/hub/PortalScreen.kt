package app.printnest.feature.hub

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.net.Uri
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.UsualPaper
import app.printnest.core.design.Guide
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Found
import app.printnest.core.hub.Hosts
import app.printnest.core.hub.LoginForm
import app.printnest.core.hub.LoginPage
import app.printnest.core.hub.PageFiles
import app.printnest.core.hub.Pages
import app.printnest.core.hub.Portal
import app.printnest.core.hub.Portals
import app.printnest.core.hub.Renewals
import app.printnest.core.hub.Source
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.start
import app.printnest.core.ui.Art
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Pill
import app.printnest.core.ui.StateView
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.Turns
import app.printnest.core.ui.troubleOf
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.Login
import app.printnest.hub.data.Logins
import app.printnest.hub.data.PolicyBook
import app.printnest.hub.data.PortalFiles
import app.printnest.hub.data.today
import app.printnest.print.service.news.Arrivals
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.WebPageSetup
import app.printnest.render.WebPdf
import app.printnest.render.cover.PolicyDesk
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.URISyntaxException
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import app.printnest.core.ui.R as Ui

/** A file that came out of a portal: a document that is ready to be printed, and the policy in it if there is one. A list has only [found]. */
data class Fetched(val document: String = "", val title: String = "", val contract: Contract? = null, val found: List<Found> = emptyList())

data class PortalState(
    val portal: Portal? = null, val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null,
    /** A login that was typed and that the page has accepted. The user is asked whether to keep it. */
    val typed: Login? = null, val filled: Boolean = false,
    /** Policies that stand on the page right now. */
    val found: List<Found> = emptyList(),
    /** What the portal has given out. The next one is shown when the sheet of the one before it is closed. */
    val files: List<Fetched> = emptyList(),
) {
    val file: Fetched? get() = files.firstOrNull()
}

/** Everything that happens around the page of a portal. The page itself is used only by the user. */
@HiltViewModel
class PortalViewModel @Inject constructor(
    saved: SavedStateHandle, @ApplicationContext private val context: Context, private val logins: Logins, private val prefs: HubPrefs, private val portalFiles: PortalFiles, private val importer: DocumentImporter, private val documents: DocumentStore,
    private val recents: RecentDao, private val desk: PolicyDesk, private val policies: PolicyBook, private val arrivals: Arrivals,
) : ViewModel(Mishaps.scope()) {
    private val id: String = saved.get<String>("id").orEmpty()
    private val _state = MutableStateFlow(PortalState())
    val state: StateFlow<PortalState> = _state.asStateFlow()

    /** What stands in the form while the user types. It never leaves the memory unless the user says so. */
    private var form: LoginForm? = null
    private var filledAt = ""

    /** The login for the page that is open, so that the safe is not opened again at every look. */
    private var kept: Pair<String, Login?>? = null
    private var refused = emptySet<String>()
    private var turn = 0

    init {
        viewModelScope.launch { _state.update { it.copy(portal = Portals.find(id) ?: Portals.own(prefs.pages.first()).firstOrNull { p -> p.id == id } ?: Portal(id, id, "")) } }
    }

    /**
     * The page of the portal. It goes on living while a policy is looked at or printed, so the list that was searched for is
     * still there when the user comes back, and nobody has to sign in again. It ends together with the screen of the portal, and
     * [rest] takes the screen away from it.
     */
    @SuppressLint("StaticFieldLeak")
    var living: WebView? = null
        private set

    fun shown(web: WebView) {
        living = web
    }

    /** Another page of the app is on the screen now. */
    fun rest(web: WebView) {
        if (web !== living) return web.destroy()
        web.onPause()
        web.lend(context)
    }

    /** Android has ended the process that draws the page. Such a page cannot be used any more. */
    fun lost(web: WebView) {
        if (living === web) living = null
        if (!web.isAttachedToWindow) web.destroy()
    }

    override fun onCleared() {
        living?.run {
            stopLoading()
            leave()
            destroy()
        }
        living = null
    }

    private var watching: Job? = null

    /** Looks at the page for as long as it is shown. Null ends it. */
    fun attend(web: WebView?) {
        watching?.cancel()
        watching = web?.let { viewModelScope.launch { while (true) { delay(if (form == null) LOOK_MS else TYPING_MS); look(it) } } }
    }

    /** The finger is on the page, perhaps on the button for signing in. What was typed until now is read before the page gets the tap. */
    fun touched(web: WebView) {
        if (form != null) viewModelScope.launch { look(web) }
    }

    private suspend fun WebView.ask(script: String): String? = withTimeoutOrNull(ANSWER_MS) { suspendCancellableCoroutine { wait -> evaluateJavascript(script) { if (wait.isActive) wait.resume(it) } } }

    /** Asked every moment while the page is open: the form for signing in first, because a tap may send it away at once, and then files that the page gives out. */
    private suspend fun look(web: WebView) {
        val portal = _state.value.portal ?: return
        val address = web.url.orEmpty()
        val host = Hosts.of(address)
        // The page of a bank on the way to a payment, for example, is none of our business.
        if (Hosts.mayFill(address, host) && Hosts.site(host) == Hosts.site(portal.host)) read(web, portal, address, host)
        // One file after the other. The next one waits in the page until the sheet of the last one is closed.
        if (_state.value.busy || _state.value.file != null) return
        PageFiles.given(web.ask(PageFiles.WATCH))?.let { file -> fetch(web, file.address, "", "attachment; filename=\"${file.name.replace('"', ' ')}\"", "") }
    }

    /** It knows only the form for signing in, and what the page shows as a list. */
    private suspend fun read(web: WebView, portal: Portal, address: String, host: String) {
        val now = LoginPage.read(web.ask(LoginPage.LOOK)) ?: return
        if (Hosts.of(now.address) != host) return
        if (now.there) {
            _state.update { it.copy(found = emptyList()) }
            if (now.password.isEmpty() && filledAt != address) {
                if (kept?.first != address) kept = address to logins.of(address)
                val login = kept?.second
                // Some pages remember the name by themselves. Whoever types another name than the one that is kept wants to sign in as somebody else.
                if (login != null && (now.user.isEmpty() || now.user == login.user)) {
                    // A form that is still being built takes nothing. It is asked again a moment later.
                    val done = "filled" in web.ask(LoginPage.fill(host, login.user, login.password)).orEmpty()
                    if (done) filledAt = address
                    _state.update { it.copy(filled = done) }
                }
            }
            form = LoginPage.typed(form, now.copy(address = address))
            return
        }
        filledAt = ""
        kept = null
        val typed = form
        form = null
        if (typed != null && typed.isFull && Hosts.of(typed.address) !in refused && logins.of(typed.address) != Login(typed.user, typed.password)) {
            place = typed.address
            _state.update { it.copy(typed = Login(typed.user, typed.password), filled = false) }
        } else if (_state.value.filled) _state.update { it.copy(filled = false) }
        // A list changes when the user scrolls or turns the page, so it is read again from time to time.
        if (turn++ % LIST_EVERY == 0 && portal.insurer.isNotEmpty()) read(web).let { found -> _state.update { it.copy(found = found) } }
    }

    private var place = ""

    fun keep() {
        val login = _state.value.typed ?: return
        lasting.launch {
            logins.keep(place, login)
            _state.update { it.copy(typed = null) }
        }
    }

    fun refuse() {
        refused = refused + Hosts.of(place)
        _state.update { it.copy(typed = null) }
    }

    fun forget() {
        lasting.launch {
            _state.value.portal?.let { logins.forget(it.host) }
            kept = null
        }
    }

    /** The policies on the page. Everything is read on the phone, and nothing is sent anywhere. */
    suspend fun read(web: WebView): List<Found> = Pages.read(web.ask(Pages.SCRIPT))?.let { page -> withContext(Dispatchers.Default) { Pages.policies(page) } }.orEmpty()

    fun watch(web: WebView) {
        viewModelScope.launch { web.ask(PageFiles.WATCH) }
    }

    /** A policy that is on its way arrives although the portal has been left. */
    private val lasting = Mishaps.scope()
    private val turns = Turns(lasting) { busy -> _state.update { it.copy(busy = busy) } }

    /** One thing after the other, so that two policies can be downloaded in quick succession. */
    private fun doing(name: String = "", block: suspend () -> Unit) {
        _state.update { it.copy(error = null) }
        turns.add(name) { troubleOf(block)?.let { error -> _state.update { it.copy(error = error) } } }
    }

    /** An impatient second tap on a download brings the same policy again. It is shown once. */
    private fun show(new: Fetched) = _state.update { s -> if (new.contract != null && s.files.any { it.contract?.id == new.contract.id }) s else s.copy(files = s.files + new) }

    /** Fetches a file that the portal gives out, reads it, and tells that it is ready to print. */
    fun fetch(web: WebView, address: String, agent: String, disposition: String, mime: String) {
        // The page may have moved on when it is the turn of this file.
        val from = web.url.orEmpty()
        doing {
            val direct = if (address.startsWith("https://")) try {
                portalFiles.fetch(address, agent, from, disposition, mime)
            } catch (_: IOException) {
                // The page itself may still get it, because it knows more about the session.
                null
            } else null
            val file = direct ?: inside(web, address, disposition) ?: throw PrintException(PrintError.ScannerProblem("The portal did not give out the file.", "Sign in again and tap the download once more. If it still does not come, open the portal in the browser: a policy in your downloads is recognised as well."))
            try {
                take(file)
            } finally {
                file.parentFile?.deleteRecursively()
            }
        }
    }

    /** Lets the page fetch the file by itself, and reads it out of the page in parts. */
    private suspend fun inside(web: WebView, address: String, disposition: String): File? {
        if (PageFiles.isWhole(address)) return PageFiles.read(address)?.let { portalFiles.keep(it, "file", disposition) }
        web.ask(PageFiles.hold(address))
        var size = 0
        val done = withTimeoutOrNull(FILE_MS) { while (size == 0) { delay(STEP_MS); size = web.ask(PageFiles.LENGTH)?.toIntOrNull() ?: -1 }; true }
        if (done == null || size <= 0) return null
        val text = StringBuilder(size)
        while (text.length < size) {
            val part = web.ask(PageFiles.piece(text.length))?.trim('"').orEmpty()
            if (part.isEmpty()) return null
            text.append(part)
        }
        web.ask(PageFiles.DROP)
        val file = PageFiles.read(text.toString()) ?: return null
        return portalFiles.keep(file, address, disposition)
    }

    private suspend fun take(file: File) {
        val list = if (file.extension.lowercase() in LISTS) withContext(Dispatchers.IO) { ListFile.read(context, Uri.fromFile(file)) } else emptyList()
        if (list.isNotEmpty()) return show(Fetched(title = file.name, found = list))
        when (val result = importer.import(listOf(Uri.fromFile(file)))) {
            is ImportResult.Ready -> {
                val document = result.document
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                val policy = desk.policy(document.id)
                val contract = policy?.let { policies.note(it, document.id) }
                if (policy != null) arrivals.tell(document, policy)
                show(Fetched(document.id, document.title, contract))
            }
            is ImportResult.Failed -> throw PrintException(result.error)
            is ImportResult.Locked -> _state.update { it.copy(ready = result.folderId) }
            is ImportResult.HandOff -> throw PrintException(PrintError.UnsupportedFile(result.name))
        }
    }

    /** Puts the page on paper as it is. */
    fun capture(web: WebView) = doing("capture") {
        val paper = UsualPaper.here()
        val document = documents.create(web.title?.ifBlank { null } ?: "Web page", DocumentKind.WEB) { out ->
            withContext(Dispatchers.Main) { WebPdf.write(web, WebPageSetup(paper.widthMm, paper.heightMm, MARGIN, MARGIN, MARGIN, MARGIN), out) }
        }
        recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
        _state.update { it.copy(ready = document.id) }
    }

    fun seen() = _state.update { it.copy(ready = null) }
    fun read() = _state.update { it.copy(error = null) }
    fun closed() = _state.update { it.copy(files = it.files.drop(1)) }

    private companion object {
        const val LOOK_MS = 700L
        const val TYPING_MS = 250L
        const val ANSWER_MS = 6_000L
        const val FILE_MS = 90_000L
        const val STEP_MS = 250L
        const val LIST_EVERY = 4
        const val MARGIN = 10f
        val LISTS = setOf("xls", "xlsx", "csv", "htm", "html")
    }
}

/** A portal inside the app. It fills in the login, recognises policies on the page, and takes over what is downloaded. */
@Composable
fun PortalScreen(links: HubLinks, at: Int, viewModel: PortalViewModel = hiltViewModel(), hub: HubViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val portal = state.portal ?: return
    val context = LocalContext.current
    var web by remember { mutableStateOf<WebView?>(null) }
    var url by rememberSaveable { mutableStateOf(portal.shortcuts.getOrNull(at)?.address ?: portal.address) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var wide by rememberSaveable { mutableStateOf(false) }
    var helped by rememberSaveable { mutableStateOf(false) }
    var taking by remember { mutableStateOf<List<Found>?>(null) }
    var picking by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked -> picking?.onReceiveValue(picked.toTypedArray()); picking = null }
    LifecycleStartEffect(web) {
        viewModel.attend(web)
        onStopOrDispose { viewModel.attend(null) }
    }
    LaunchedEffect(state.ready) { state.ready?.let { viewModel.seen(); links.document(it) } }
    BackHandler(canGoBack) { web?.goBack() }
    if (portal.isApp) {
        LaunchedEffect(Unit) { context.openApp(portal); links.back() }
        return
    }
    fun go(address: String) { failure = null; url = address; web?.loadUrl(address) }
    Scaffold(
        topBar = {
            Column {
                TopBar(portal.title, links.back) {
                    IconButton({ failure = null; web?.reload() }) { Glyph(Ui.drawable.ic_refresh, label = stringResource(R.string.hub_load_again)) }
                    IconButton({ menu = true }) { Glyph(Ui.drawable.ic_more_vert, label = stringResource(R.string.hub_more)) }
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                        DropdownMenuItem({ Text(if (wide) stringResource(R.string.hub_show_as_phone) else stringResource(R.string.hub_show_as_computer)) }, { menu = false; wide = !wide; web?.let { it.shape(wide); it.reload() } }, leadingIcon = { Glyph(Ui.drawable.ic_computer) })
                        DropdownMenuItem({ Text(stringResource(R.string.hub_print_page)) }, { menu = false; web?.let(viewModel::capture) }, leadingIcon = { Glyph(Ui.drawable.ic_print) })
                        DropdownMenuItem({ Text(stringResource(R.string.hub_open_browser)) }, { menu = false; context.start(Intent(Intent.ACTION_VIEW, Uri.parse(web?.url ?: portal.address))) }, leadingIcon = { Glyph(Ui.drawable.ic_open_in_new) })
                        DropdownMenuItem({ Text(stringResource(R.string.hub_forget_login)) }, { menu = false; viewModel.forget() }, leadingIcon = { Glyph(Ui.drawable.ic_key) })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glyph(if (url.startsWith("https://")) Ui.drawable.ic_lock else Ui.drawable.ic_warning, size = 16.dp, tint = if (url.startsWith("https://")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    Text(Hosts.of(url), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (state.filled) Text(stringResource(R.string.hub_login_filled), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (progress < 100 && failure == null) LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
                if (portal.shortcuts.isNotEmpty()) ToolRow(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { portal.shortcuts.forEach { s -> Pill(s.title, url == s.address, icon = Ui.drawable.ic_event_repeat) { go(s.address) } } }
                if (portal.steps.isNotEmpty() && !helped) Note(stringResource(R.string.hub_after_signing, portal.steps.joinToString(" \u203a ")), Modifier.padding(horizontal = 12.dp, vertical = 4.dp), icon = Ui.drawable.ic_info, action = stringResource(R.string.hub_ok), onAction = { helped = true })
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                Column(Modifier.navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.typed != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Glyph(Ui.drawable.ic_key, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.hub_keep_login_phone), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(viewModel::refuse) { Text(stringResource(R.string.hub_no)) }
                        TextButton(viewModel::keep) { Text(stringResource(R.string.hub_keep)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton({ web?.goBack() }, enabled = canGoBack) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.hub_previous_page)) }
                        val count = state.found.size
                        BigButton(
                            if (count == 0) stringResource(R.string.hub_read_page) else if (count == 1) stringResource(R.string.hub_take_over_1_policy) else stringResource(R.string.hub_take_over_policies, count),
                            { web?.let { w -> if (count > 0) taking = state.found else hub.readPage({ viewModel.read(w) }) { taking = it } } }, Modifier.weight(1f), enabled = !state.busy && failure == null, icon = Ui.drawable.ic_table_chart, tonal = count == 0,
                        )
                        IconButton({ web?.let(viewModel::capture) }, enabled = !state.busy) { Glyph(Ui.drawable.ic_print, label = stringResource(R.string.hub_print_page)) }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inside ->
        Box(
            Modifier.fillMaxSize().padding(inside).pointerInput(web) {
                awaitPointerEventScope { while (true) { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); web?.let(viewModel::touched) } }
            },
        ) {
            if (failure == null || web != null) Page(
                viewModel, url, wide, onCreated = { web = it; progress = it.progress; canGoBack = it.canGoBack() }, onProgress = { progress = it }, onPage = { address, back -> url = address; canGoBack = back }, onFailure = { address, reason -> url = address; failure = reason },
                onGone = { web = null; canGoBack = false; failure = it }, onPick = { back, kinds -> picking?.onReceiveValue(null); picking = back; try { files.launch(kinds) } catch (_: ActivityNotFoundException) { back.onReceiveValue(null); picking = null } },
            )
            failure?.let { reason -> Surface(Modifier.fillMaxSize()) { StateView(Art.PROBLEM, stringResource(R.string.hub_page_did_not_load), reason, action = stringResource(R.string.hub_try_again), onAction = { failure = null; web?.loadUrl(url) }) } }
            if (state.busy) Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large, shadowElevation = 8.dp) {
                Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(); Spacer(Modifier.width(16.dp)); Text(stringResource(R.string.hub_one_moment)) }
            }
        }
    }
    taking?.let { FoundSheet(it, Source.PORTAL, hub) { taking = null } }
    state.file?.let { f -> if (f.found.isNotEmpty()) FoundSheet(f.found, Source.LIST, hub, viewModel::closed) else FileSheet(f, links, viewModel::closed) }
    state.error?.let { e -> androidx.compose.material3.AlertDialog(viewModel::read, { TextButton(viewModel::read) { Text(stringResource(R.string.hub_ok)) } }, title = { Text(e.title) }, text = { Text("${e.message}\n\n${e.nextStep}") }) }
}

/** What to do with a file that has just come out of a portal. */
@Composable
private fun FileSheet(file: Fetched, links: HubLinks, onDismiss: () -> Unit) = PlainSheet(onDismiss, 12.dp) {
    GuideArt(Guide.ARRIVE, Modifier.fillMaxWidth().heightIn(max = 170.dp))
    val c = file.contract
    Text(if (c != null) stringResource(R.string.hub_policy_ready_print) else stringResource(R.string.hub_file_here), style = MaterialTheme.typography.headlineSmall)
    Text(if (c != null) listOf(c.name, c.about, Renewals.words(c, today())).filter { it.isNotBlank() }.joinToString(" \u00b7 ") else file.title, style = MaterialTheme.typography.bodyLarge)
    BigButton(stringResource(R.string.hub_print_or_send_2), { onDismiss(); links.document(file.document) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print)
    if (c != null) BigButton(stringResource(R.string.hub_open_its_page_hub), { onDismiss(); links.go("policy/${c.id}") }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_policy, tonal = true)
}

/** A phone tells a page how wide it is. Some portals only work well when they believe that they are on a computer. */
private fun WebView.shape(wide: Boolean) {
    val usual = WebSettings.getDefaultUserAgent(context)
    settings.userAgentString = if (wide) usual.replace(Regex("\\(Linux; Android [^)]*\\)"), "(X11; Linux x86_64)").replace(" Mobile ", " ").replace(Regex("Version/\\S+ "), "") else usual.replace("; wv)", ")").replace(Regex("Version/\\S+ "), "")
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
}

/** Opens what a page hands to another app: a payment in the UPI app of the user, a phone number, a chat. The user goes on there. */
private fun Context.hand(link: Uri): Boolean {
    val intent = try {
        if (link.scheme == "intent") Intent.parseUri(link.toString(), Intent.URI_INTENT_SCHEME) else if (link.scheme in HANDED) Intent(Intent.ACTION_VIEW, link) else return true
    } catch (_: URISyntaxException) {
        return true
    }
    // A page may only ask for what every browser may ask for, never for a certain part of another app.
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    start(intent)
    return true
}

private val HANDED = setOf("upi", "tez", "gpay", "phonepe", "paytmmp", "credpay", "tel", "mailto", "sms", "whatsapp", "geo", "market")

/** Scripts run, because the portals need them, but they get no bridge into the app and no access to files. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Page(
    viewModel: PortalViewModel, start: String, wide: Boolean, onCreated: (WebView) -> Unit, onProgress: (Int) -> Unit, onPage: (String, Boolean) -> Unit, onFailure: (String, String) -> Unit, onGone: (String) -> Unit,
    onPick: (ValueCallback<Array<Uri>>, Array<String>) -> Unit,
) {
    val noEngine = stringResource(R.string.hub_android_updating_its_web_engine)
    val outOfMemory = stringResource(R.string.hub_page_needed_more_memory_than)
    val unsafe = stringResource(R.string.hub_certificate_page_not_valid_so)
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val old = viewModel.living?.apply {
                leave()
                lend(context)
                onResume()
            }
            val web = old ?: WebPdf.newWebView(MutableContextWrapper(context))?.apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    setGeolocationEnabled(false)
                    setSupportMultipleWindows(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                shape(wide)
            }
            // The screen may be another one than the last time, so the page tells everything to this one from now on.
            web?.apply {
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) = onProgress(newProgress)
                    override fun onShowFileChooser(view: WebView, back: ValueCallback<Array<Uri>>, wanted: FileChooserParams): Boolean {
                        onPick(back, wanted.acceptTypes.filter { '/' in it }.ifEmpty { listOf("*/*") }.toTypedArray())
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    /** Android ended the process that draws the page. Without this answer it would end the whole app as well. */
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        viewModel.lost(view)
                        onGone(outOfMemory)
                        return true
                    }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = if (request.url.scheme in setOf("http", "https", "about", "blob", "data")) false else !request.isForMainFrame || !(request.hasGesture() || request.isRedirect) || view.context.hand(request.url)
                    /** Only a page that has really opened counts. Old web engines also announce a download as a new page, and take it back without a word. */
                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = onPage(url, view.canGoBack())
                    override fun onPageFinished(view: WebView, url: String) = viewModel.watch(view)
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame && request.url.scheme in setOf("http", "https")) onFailure(request.url.toString(), error.description.toString())
                    }
                    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                        handler.cancel()
                        if (error.url == view.url || view.url == null) onFailure(error.url, unsafe)
                    }
                }
                setDownloadListener { address, agent, disposition, mime, _ -> viewModel.fetch(this, address, agent.orEmpty(), disposition.orEmpty(), mime.orEmpty()) }
                viewModel.shown(this)
                onCreated(this)
                if (old == null) loadUrl(start)
            } ?: View(context).also { onGone(noEngine) }
        },
        onRelease = { (it as? WebView)?.let(viewModel::rest) },
    )
}

/** Takes the page out of the screen that has shown it last. */
private fun WebView.leave() {
    (parent as? ViewGroup)?.removeView(this)
}

/** A page that outlives its screen must not hold on to it, but it needs the one that shows it, for example to open a list of choices. */
private fun WebView.lend(to: Context) {
    (context as? MutableContextWrapper)?.baseContext = to
}

