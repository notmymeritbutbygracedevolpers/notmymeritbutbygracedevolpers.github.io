package app.printnest.feature.web

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.UsualPaper
import app.printnest.core.model.PrintError
import app.printnest.core.ui.Art
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.StateView
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import app.printnest.core.ui.troubleOf
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.WebPageSetup
import app.printnest.render.WebPdf
import dagger.hilt.android.lifecycle.HiltViewModel
import java.net.URLEncoder
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.printnest.core.ui.R as Ui

data class WebState(val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null)

@HiltViewModel
class WebViewModel @Inject constructor(private val documents: DocumentStore, private val recents: RecentDao) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(WebState())
    val state: StateFlow<WebState> = _state.asStateFlow()

    private var work: Job? = null

    /** The page is gone, so there is nothing left to capture. */
    fun abort() {
        work?.cancel()
        _state.value = WebState()
    }

    /** The WebView has to be used on the main thread. Only the finished file is handled elsewhere. */
    fun capture(web: WebView) {
        if (_state.value.busy) return
        _state.value = WebState(busy = true)
        val title = web.title?.ifBlank { null } ?: web.url ?: "Web page"
        val paper = UsualPaper.here()
        work = viewModelScope.launch {
            val error = troubleOf {
                val document = documents.create(title, DocumentKind.WEB) { out ->
                    withContext(Dispatchers.Main) { WebPdf.write(web, WebPageSetup(paper.widthMm, paper.heightMm, MARGIN, MARGIN, MARGIN, MARGIN), out) }
                }
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                _state.value = WebState(ready = document.id)
            }
            if (error != null) _state.value = WebState(error = error)
        }
    }

    fun shown() = _state.update { WebState() }

    private companion object {
        const val MARGIN = 10f
    }
}

/** Turns what was typed into an address. Words become a web search. */
internal fun toUrl(typed: String): String {
    val text = typed.trim()
    return when {
        text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true) -> text
        ' ' !in text && '.' in text && !text.endsWith('.') -> "https://$text"
        else -> "https://duckduckgo.com/?q=" + URLEncoder.encode(text, "UTF-8")
    }
}

/** [start] is a link that another app has shared. It is empty when the screen is opened from Home. */
@Composable
fun WebScreen(onBack: () -> Unit, onReady: (String) -> Unit, start: String = "", viewModel: WebViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var address by rememberSaveable { mutableStateOf(start) }
    var url by rememberSaveable { mutableStateOf(start.ifBlank { null }?.let(::toUrl)) }
    var progress by remember { mutableIntStateOf(100) }
    var failure by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    val outOfMemory = stringResource(R.string.web_page_needed_more_memory_than)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.ready) { state.ready?.let { viewModel.shown(); onReady(it) } }
    BackHandler(canGoBack) { web?.goBack() }
    // After an address was entered, the page gets the focus. Android 8 would give it back to the only field, and with it comes the keyboard.
    var entered by remember { mutableIntStateOf(0) }
    LaunchedEffect(entered, web) {
        if (entered > 0) {
            web?.requestFocus()
            keyboard?.hide()
        }
    }
    val go: () -> Unit = {
        if (address.isNotBlank()) {
            val target = toUrl(address)
            failure = null
            gone = false
            focus.clearFocus()
            entered++
            url = target
            web?.loadUrl(target)
        }
    }

    val low = isSideways()
    val line: @Composable (Modifier) -> Unit = { m ->
        OutlinedTextField(
            address, { address = it }, m, placeholder = { Text(stringResource(R.string.web_type_address_or_search), maxLines = 1) }, singleLine = true, shape = MaterialTheme.shapes.large,
            leadingIcon = { Glyph(if (url?.startsWith("https://") == true) Ui.drawable.ic_lock else Ui.drawable.ic_language) }, trailingIcon = { IconButton(go) { Glyph(Ui.drawable.ic_arrow_forward, label = stringResource(R.string.web_go)) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() }),
        )
    }
    val keys: @Composable (Modifier) -> Unit = { m ->
        IconButton({ web?.goBack() }, enabled = canGoBack) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.web_previous_page)) }
        IconButton({ web?.reload() }) { Glyph(Ui.drawable.ic_refresh, label = stringResource(R.string.web_load_again)) }
        BigButton(stringResource(R.string.web_print_page), { web?.let(viewModel::capture) }, m, icon = Ui.drawable.ic_print_fill, enabled = !state.busy && progress == 100 && failure == null)
    }
    Scaffold(
        topBar = {
            // A phone on its side is low. The address and the buttons share one line there, and the page gets the rest.
            if (low) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                    IconButton(onBack) { Glyph(Ui.drawable.ic_close, label = stringResource(R.string.web_back)) }
                    line(Modifier.weight(1f))
                    if (url != null) keys(Modifier)
                }
            } else {
                TopBar(stringResource(R.string.web_print_web_page), onBack)
            }
        },
        bottomBar = {
            if (url != null && !low) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { keys(Modifier.weight(1f)) }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!low) line(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
            if (progress < 100) LinearProgressIndicator({ progress / 100f }, Modifier.fillMaxWidth())
            if (url?.startsWith("http://") == true) Note(stringResource(R.string.web_page_not_encrypted_do_not), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), icon = Ui.drawable.ic_warning, warning = true)
            state.error?.let { Note("${it.message} ${it.nextStep}", Modifier.padding(16.dp), warning = true) }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (url == null) {
                    StateView(Art.WEB, stringResource(R.string.web_any_page_paper), stringResource(R.string.web_recipes_tickets_notes_open_page))
                } else {
                    if (!gone) {
                        Browser(
                            url.orEmpty(), onCreated = { web = it }, onProgress = { progress = it },
                            onPage = { at, back -> url = at; address = at; canGoBack = back; failure = null }, onFailure = { failure = it },
                            onGone = { gone = true; web = null; canGoBack = false; progress = 100; failure = outOfMemory; viewModel.abort() },
                        )
                    }
                    failure?.let { reason -> Surface(Modifier.fillMaxSize()) { StateView(Art.PROBLEM, stringResource(R.string.web_page_did_not_load), reason, action = stringResource(R.string.web_try_again), onAction = go) } }
                }
                if (state.busy) Surface(Modifier.align(Alignment.Center), shape = MaterialTheme.shapes.large, shadowElevation = 8.dp) {
                    Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { CircularProgressIndicator(); Text(stringResource(R.string.web_making_pages)) }
                }
            }
        }
    }
}

/** Scripts run, because most pages need them, but they get no bridge into the app and no access to files. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Browser(start: String, onCreated: (WebView) -> Unit, onProgress: (Int) -> Unit, onPage: (String, Boolean) -> Unit, onFailure: (String) -> Unit, onGone: () -> Unit) {
    val noEngine = stringResource(R.string.web_android_updating_its_web_engine)
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebPdf.newWebView(context)?.apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    setGeolocationEnabled(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    builtInZoomControls = true
                    displayZoomControls = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) = onProgress(newProgress)
                }
                webViewClient = object : WebViewClient() {
                    /** Android ended the process that draws the page. Without this answer it would end the whole app as well. */
                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true.also { onGone() }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = request.url.scheme !in setOf("http", "https")
                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = onPage(url, view.canGoBack())
                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = onPage(url, view.canGoBack())
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) onFailure(error.description.toString())
                    }
                }
                onCreated(this)
                loadUrl(start)
            } ?: View(context).also {
                onGone()
                onFailure(noEngine)
            }
        },
        onRelease = { (it as? WebView)?.destroy() },
    )
}
