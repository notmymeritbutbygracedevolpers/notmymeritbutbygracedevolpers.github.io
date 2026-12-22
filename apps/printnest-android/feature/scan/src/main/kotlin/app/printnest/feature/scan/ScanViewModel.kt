package app.printnest.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.print.net.ErrorMapper
import app.printnest.print.net.LinkRegistry
import app.printnest.print.net.TcpLinkFactory
import app.printnest.print.net.TlsLinkFactory
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImageEdit
import app.printnest.render.ImageTools
import app.printnest.render.PdfOutput
import app.printnest.render.Quad
import app.printnest.render.ScanFilter
import app.printnest.render.TextOverlay
import app.printnest.render.takeCopy
import app.printnest.scan.escl.EsclClient
import app.printnest.scan.escl.ScanColor
import app.printnest.scan.escl.ScanRequest
import app.printnest.scan.escl.ScanSource
import app.printnest.scan.escl.ScannerCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.URI
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ScanPage(
    val id: String, val file: File, val quad: Quad = Quad.FULL, val filter: ScanFilter = ScanFilter.ORIGINAL, val quarterTurns: Int = 0, val overlays: List<TextOverlay> = emptyList(),
)

data class ScannerChoice(val name: String, val url: String)

data class NetworkScanState(
    val scanner: ScannerChoice, val capabilities: ScannerCapabilities? = null, val source: ScanSource = ScanSource.GLASS, val color: ScanColor = ScanColor.COLOR, val dpi: Int = 300, val scanning: Boolean = false,
)

data class ScanState(
    val pages: List<ScanPage> = emptyList(), val current: Int = 0, val busy: Boolean = false, val error: PrintError? = null, val network: NetworkScanState? = null, val ready: String? = null,
) {
    val page: ScanPage? get() = pages.getOrNull(current)
}

@HiltViewModel
class ScanViewModel @Inject constructor(
    saved: SavedStateHandle,
    @ApplicationContext private val context: Context,
    printers: PrinterRepository,
    private val documents: DocumentStore,
    private val recents: RecentDao,
) : ViewModel() {
    private val folder = File(context.cacheDir, "scan/${UUID.randomUUID()}")
    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state.asStateFlow()
    val scanners: StateFlow<List<ScannerChoice>> = printers.printers.map { list -> list.mapNotNull { p -> p.scannerUrl?.let { ScannerChoice(p.displayName, it) } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var camera: File? = null
    private var working: Job? = null

    /** Fingerprints seen in this session, so that a scanner cannot change its identity halfway. */
    private val certificates = HashMap<String, String>()

    init {
        saved.get<String>("scanner")?.takeIf { it.isNotBlank() }?.let { openScanner(ScannerChoice("", it)) }
    }

    /** A place for the camera app to put its picture. */
    fun cameraTarget(): Uri {
        folder.mkdirs()
        val file = File(folder, "${UUID.randomUUID()}.jpg")
        camera = file
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun cameraDone(taken: Boolean) {
        val file = camera ?: return
        camera = null
        if (taken && file.length() > 0) add(listOf(file), findEdges = true) else file.delete()
    }

    /** Pages from the document scanner are cut out already. Plain pictures still need their edges found. */
    fun import(uris: List<Uri>, findEdges: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val files = withContext(Dispatchers.IO) {
                    folder.mkdirs()
                    uris.map { uri -> File(folder, UUID.randomUUID().toString()).also { context.takeCopy(uri, it) } }
                }
                add(files, findEdges)
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            }
        }
    }

    private fun add(files: List<File>, findEdges: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val pages = withContext(Dispatchers.Default) {
                    files.map { file ->
                        val bitmap = ImageTools.decode(file, ImageTools.SCREEN_PIXELS)
                        val quad = if (findEdges) ImageTools.findPage(bitmap) else null
                        bitmap.recycle()
                        ScanPage(UUID.randomUUID().toString(), file, quad ?: Quad.FULL, if (quad != null) ScanFilter.ENHANCED else ScanFilter.ORIGINAL)
                    }
                }
                _state.update { it.copy(busy = false, pages = it.pages + pages, current = it.pages.size, network = null) }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    fun select(index: Int) = _state.update { it.copy(current = index) }
    fun edit(change: (ScanPage) -> ScanPage) = _state.update { s -> s.copy(pages = s.pages.mapIndexed { i, p -> if (i == s.current) change(p) else p }) }
    fun filterAll(filter: ScanFilter) = _state.update { s -> s.copy(pages = s.pages.map { it.copy(filter = filter) }) }

    fun delete() = _state.update { s ->
        val left = s.pages.filterIndexed { i, _ -> i != s.current }
        s.copy(pages = left, current = s.current.coerceAtMost((left.size - 1).coerceAtLeast(0)))
    }

    fun move(by: Int) = _state.update { s ->
        val to = s.current + by
        if (to !in s.pages.indices) s else s.copy(pages = s.pages.toMutableList().apply { add(to, removeAt(s.current)) }, current = to)
    }

    suspend fun original(page: ScanPage): Bitmap? = guarded { ImageTools.decode(page.file, ImageTools.SCREEN_PIXELS) }
    suspend fun result(page: ScanPage): Bitmap? = guarded { develop(page, ImageTools.SCREEN_PIXELS) }

    private suspend fun <T> guarded(block: () -> T): T? = withContext(Dispatchers.Default) {
        try {
            block()
        } catch (e: PrintException) {
            _state.update { it.copy(error = e.error) }
            null
        } catch (_: OutOfMemoryError) {
            _state.update { it.copy(error = PrintError.NotEnoughMemory) }
            null
        }
    }

    suspend fun findEdges(page: ScanPage): Quad? = guarded {
        val bitmap = ImageTools.decode(page.file, ImageTools.SCREEN_PIXELS)
        ImageTools.findPage(bitmap).also { bitmap.recycle() }
    }

    /** Original picture, then corners, then rotation, filter and text. The preview and the PDF both come from here. */
    private fun develop(page: ScanPage, pixels: Int): Bitmap {
        val source = ImageTools.decode(page.file, pixels)
        val flat = if (page.quad == Quad.FULL) source else ImageTools.straighten(source, page.quad).also { source.recycle() }
        val turned = ImageTools.apply(flat, ImageEdit(quarterTurns = page.quarterTurns))
        val out = ImageTools.filter(turned, page.filter)
        turned.recycle()
        ImageTools.drawText(out, page.overlays)
        return out
    }

    fun finish() {
        val pages = _state.value.pages
        if (pages.isEmpty()) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                val title = "Scan ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())}"
                val document = documents.create(title, DocumentKind.SCAN) { out -> PdfOutput.fromImages(pages.asSequence().map { develop(it, ImageTools.PRINT_PIXELS) }, out) }
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                _state.update { it.copy(busy = false, ready = document.id) }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    fun opened() = _state.update { it.copy(ready = null) }
    fun dismissError() = _state.update { it.copy(error = null) }

    // ---- Network scanners ----

    private fun client(url: String, registry: LinkRegistry): EsclClient {
        val uri = URI(url)
        val secure = uri.scheme == "https"
        val port = if (uri.port > 0) uri.port else if (secure) 443 else 80
        val links = if (secure) TlsLinkFactory(uri.host, port, certificates[url]) { certificates[url] = it } else TcpLinkFactory(uri.host, port)
        return EsclClient(registry.track(links), "${uri.host}:$port", uri.path.ifBlank { "eSCL" })
    }

    fun openScanner(choice: ScannerChoice) {
        _state.update { it.copy(network = NetworkScanState(choice)) }
        working = viewModelScope.launch {
            talk(choice) { client ->
                val caps = client.capabilities()
                val first = caps.sources.entries.first()
                _state.update { s ->
                    s.copy(network = NetworkScanState(ScannerChoice(choice.name.ifBlank { caps.makeAndModel }, choice.url), caps, first.key, first.value.colors.first(), first.value.resolutions.minBy { kotlin.math.abs(it - 300) }))
                }
            }
        }
    }

    fun changeNetwork(change: (NetworkScanState) -> NetworkScanState) = _state.update { s -> s.copy(network = s.network?.let(change)) }

    fun scanNow() {
        val setup = _state.value.network ?: return
        val caps = setup.capabilities ?: return
        changeNetwork { it.copy(scanning = true) }
        working = viewModelScope.launch {
            val files = ArrayList<File>()
            val done = talk(setup.scanner) { client ->
                val job = client.start(caps, ScanRequest(setup.source, setup.color, setup.dpi, A4_W, A4_H))
                var waits = 0
                while (waits < MAX_WAITS) {
                    folder.mkdirs()
                    val file = File(folder, "${UUID.randomUUID()}.jpg")
                    when (file.outputStream().use { client.nextPage(job, it) }) {
                        EsclClient.PageResult.PAGE -> {
                            files += file
                            waits = 0
                            if (setup.source == ScanSource.GLASS) return@talk
                        }
                        EsclClient.PageResult.WAIT -> {
                            waits++
                            Thread.sleep(WAIT_MS)
                        }
                        EsclClient.PageResult.DONE -> return@talk
                    }
                }
            }
            changeNetwork { it.copy(scanning = false) }
            if (files.isNotEmpty()) add(files, findEdges = false) else if (done) _state.update { it.copy(error = PrintError.PrinterRejectedJob("The scanner finished without sending a page.")) }
        }
    }

    fun closeScanner() {
        working?.cancel()
        _state.update { it.copy(network = null) }
    }

    /** Returns false after a failure, which is shown on screen. */
    private suspend fun talk(choice: ScannerChoice, block: (EsclClient) -> Unit): Boolean {
        val registry = LinkRegistry()
        return try {
            withContext(Dispatchers.IO) { shielded({ IOException("The scanner sent an answer that PrintNest does not understand.", it) }) { block(client(choice.url, registry)) } }
            true
        } catch (e: IOException) {
            _state.update { it.copy(error = ErrorMapper.map(e, choice.name.ifBlank { "the scanner" }), network = it.network?.copy(scanning = false)) }
            false
        } finally {
            registry.close()
        }
    }

    override fun onCleared() {
        folder.deleteRecursively()
    }

    private companion object {
        const val A4_W = 210f
        const val A4_H = 297f
        const val WAIT_MS = 1_000L
        const val MAX_WAITS = 90
    }
}
