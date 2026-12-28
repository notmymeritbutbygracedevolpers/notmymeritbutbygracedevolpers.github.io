package app.printnest.feature.cover

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.Printer
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.policy.AgentSeal
import app.printnest.core.policy.AmountStyle
import app.printnest.core.policy.ContactMatcher
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.CoverNote
import app.printnest.core.policy.CoverStyle
import app.printnest.core.policy.Policy
import app.printnest.core.policy.Suggestion
import app.printnest.core.policy.Taught
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.print.service.ActivePrinter
import app.printnest.print.service.PrintRuns
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentStore
import app.printnest.render.ImageTools
import app.printnest.render.ImportResult
import app.printnest.render.PdfPages
import app.printnest.render.cover.CoverDesk
import app.printnest.render.cover.CoverStore
import app.printnest.render.cover.KeptCover
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.share.PhoneBook
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [part] counts the fields first and then the free texts. -1 means that nothing is picked. */
data class CoverState(
    val cover: Cover = Cover.EMPTY, val part: Int = -1, val outlines: Boolean = false, val background: Bitmap? = null, val printBackground: Boolean = false, val policy: Policy? = null, val document: String = "",
    val likely: List<Suggestion> = emptyList(), val steps: Int = 0, val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null, val printed: Boolean = false,
) {
    val style: CoverStyle? get() = if (part in CoverField.entries.indices) cover.style(CoverField.entries[part]) else cover.notes.getOrNull(part - CoverField.entries.size)?.style
}

@OptIn(FlowPreview::class)
@HiltViewModel
class CoverViewModel @Inject constructor(
    saved: SavedStateHandle, @ApplicationContext private val context: android.content.Context, val store: CoverStore, private val policies: PolicyDesk, private val importer: DocumentImporter, private val book: PhoneBook, private val documents: DocumentStore,
    private val runs: PrintRuns, active: ActivePrinter,
) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(CoverState())
    val state: StateFlow<CoverState> = _state.asStateFlow()
    val desk: StateFlow<CoverDesk?> = store.desk
    val printer: StateFlow<Printer?> = active.printer.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val past = ArrayDeque<Cover>()

    /** The document whose cover is checked here, before it is printed on another page. Empty when the studio was opened by itself. */
    private val opened = saved.get<String>("document").orEmpty()
    val checking: Boolean get() = opened.isNotEmpty()

    /** What the phone has kept so far. Null until it was read. */
    private var kept: Cover? = null

    init {
        viewModelScope.launch {
            val desk = store.open()
            val first = desk.current.takeIf { c -> c.texts.any { it.key != CoverField.TO && it.value.isNotBlank() } } ?: desk.fresh()
            kept = first
            _state.update { it.copy(cover = first) }
            if (checking) read(opened)
        }
        // The page that waits below shows and prints the same cover, so it has to know every change.
        viewModelScope.launch { _state.map { it.document to it.cover }.distinctUntilChanged().collect { (document, cover) -> store.draft(document, cover) } }
        // What is typed is on the phone a moment later, so nothing has to be typed twice.
        viewModelScope.launch { _state.map { it.cover }.distinctUntilChanged().drop(1).debounce(SAVE_MS).collect { keep(it) } }
    }

    private suspend fun keep(cover: Cover) {
        store.change { it.copy(current = cover) }
        kept = cover
    }

    /** The last letters can be younger than the pause before they are saved. */
    override fun onCleared() {
        val cover = _state.value.cover
        if (kept != null && cover != kept) Mishaps.finish { keep(cover) }
    }

    // ---- Filling in ----

    /** Reads a policy that is open in the app already. */
    private suspend fun read(document: String) {
        val policy = policies.policy(document)
        if (policy == null) {
            _state.update { it.copy(error = PrintError.ScannerProblem("No policy was recognised in this PDF.", "Type the details, or choose another file.")) }
            return
        }
        remember()
        val cover = policies.cover(policy, document)
        _state.update { it.copy(cover = cover, policy = policy, document = document) }
        suggest()
    }

    /** Reads a policy from a file. */
    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        work {
            when (val result = importer.import(uris.take(1))) {
                is ImportResult.Ready -> read(result.document.id)
                is ImportResult.Failed -> _state.update { it.copy(error = result.error) }
                is ImportResult.Locked -> _state.update { it.copy(error = PrintError.PasswordNeeded) }
                is ImportResult.HandOff -> _state.update { it.copy(error = PrintError.UnsupportedFile(result.name)) }
            }
        }
    }

    // ---- Showing the app where something stands ----

    /** The first pages of the policy: their words, and what is needed to draw them. */
    suspend fun paper(): Paper? {
        val id = _state.value.document.ifEmpty { return null }
        var paper: Paper? = null
        val error = troubleOf { paper = Paper(withContext(Dispatchers.IO) { PdfPages.open(documents.pdf(id)) }, policies.pages(id)) }
        if (error != null) _state.update { it.copy(error = error) }
        return paper
    }

    /** The user has tapped on words of the policy. False when they cannot be a [field]. */
    suspend fun teach(page: Int, picked: Collection<Int>, field: Taught): Boolean {
        val id = _state.value.document
        val before = store.drafts.value[id]
        val policy = policies.teach(id, page, picked, field) ?: return false
        remember()
        val cover = store.drafts.value[id]?.takeIf { it != before } ?: policies.cover(policy, id)
        _state.update { it.copy(policy = policy, cover = cover) }
        return true
    }

    /** Looks for the customer among the contacts, because insurers hide most digits of the phone number. */
    fun suggest() {
        val policy = _state.value.policy ?: return
        viewModelScope.launch {
            val found = ContactMatcher.rank(policy, book.people(), 4)
            _state.update { it.copy(likely = found) }
        }
    }

    fun pick(person: Suggestion) = setText(CoverField.MOBILE, CoverFiller.mobile(ContactMatcher.ten(person.number)))

    // ---- Changing ----

    /** Call before a change that can be taken back. */
    fun remember() {
        if (past.lastOrNull() == _state.value.cover) return
        past.addLast(_state.value.cover)
        if (past.size > MOST_STEPS) past.removeFirst()
        _state.update { it.copy(steps = past.size) }
    }

    fun undo() {
        val before = past.removeLastOrNull() ?: return
        _state.update { it.copy(cover = before, steps = past.size, part = -1) }
    }

    fun setText(field: CoverField, text: String) = _state.update { it.copy(cover = it.cover.with(field, text)) }
    fun setNote(id: String, text: String) = _state.update { s -> s.copy(cover = s.cover.copy(notes = s.cover.notes.map { if (it.id == id) it.copy(text = text) else it })) }

    fun addNote() {
        remember()
        _state.update { s ->
            val note = CoverNote(UUID.randomUUID().toString(), "Text", CoverStyle(50f, 85f, 18f))
            s.copy(cover = s.cover.copy(notes = s.cover.notes + note), part = CoverField.entries.size + s.cover.notes.size)
        }
    }

    fun removeNote(id: String) {
        remember()
        _state.update { s -> s.copy(cover = s.cover.copy(notes = s.cover.notes.filter { it.id != id }), part = -1) }
    }

    fun choose(part: Int) = _state.update { it.copy(part = part) }

    fun restyle(part: Int, change: (CoverStyle) -> CoverStyle) {
        rememberOnce(part)
        _state.update { s ->
            val fields = CoverField.entries
            s.copy(
                cover = if (part in fields.indices) s.cover.with(fields[part], change(s.cover.style(fields[part]))) else s.cover.copy(notes = s.cover.notes.mapIndexed { i, n -> if (i == part - fields.size) n.copy(style = change(n.style)) else n }),
            )
        }
    }

    private var lastPart = -1
    private var lastTime = 0L

    /** Many small changes to one part, as from a slider or a finger, are a single step back. */
    private fun rememberOnce(part: Int) {
        val now = SystemClock.uptimeMillis()
        if (part != lastPart || now - lastTime > SAME_STEP_MS) remember()
        lastPart = part
        lastTime = now
    }

    /** Puts every part back to the place it has on the printed envelope. */
    fun resetPlaces() {
        remember()
        _state.update { it.copy(cover = it.cover.copy(styles = Cover.STYLES)) }
        viewModelScope.launch { store.change { it.copy(styles = Cover.STYLES) } }
    }

    /** From now on every new cover has the places that are set now. */
    fun keepPlaces() {
        val styles = _state.value.cover.styles
        viewModelScope.launch { store.change { it.copy(styles = Cover.STYLES + styles) } }
    }

    fun startNew() {
        remember()
        viewModelScope.launch {
            val fresh = store.open().fresh()
            _state.update { it.copy(cover = fresh, policy = null, likely = emptyList(), document = "", part = -1) }
        }
    }

    fun toggleOutlines() = _state.update { it.copy(outlines = !it.outlines) }

    fun setAmountStyle(style: AmountStyle) {
        val before = desk.value?.amount ?: AmountStyle.POINT
        viewModelScope.launch { store.change { it.copy(amount = style) } }
        val number = _state.value.cover.text(CoverField.AMOUNT).filter { it.isDigit() || it == ',' }.trim(',')
        if (number.isNotEmpty() && before != style) setText(CoverField.AMOUNT, style.write(number))
    }

    // ---- The seal ----

    fun useSeal(seal: AgentSeal) {
        remember()
        _state.update { it.copy(cover = it.cover.with(seal)) }
        viewModelScope.launch { store.change { it.copy(seal = seal.id) } }
    }

    fun saveSeal(seal: AgentSeal) {
        viewModelScope.launch { store.change { d -> d.copy(seals = if (d.seals.any { it.id == seal.id }) d.seals.map { if (it.id == seal.id) seal else it } else d.seals + seal, seal = seal.id) } }
        _state.update { it.copy(cover = it.cover.with(seal)) }
    }

    fun deleteSeal(seal: AgentSeal) {
        viewModelScope.launch { store.change { d -> d.copy(seals = d.seals.filter { it.id != seal.id }) } }
    }

    // ---- Earlier covers ----

    fun open(kept: KeptCover) {
        remember()
        // It belongs to another customer than the document that was open.
        _state.update { it.copy(cover = kept.cover, policy = null, likely = emptyList(), document = "", part = -1) }
    }

    fun forget(kept: KeptCover) {
        viewModelScope.launch { store.change { d -> d.copy(kept = d.kept.filter { it.id != kept.id }) } }
    }

    // ---- A picture behind the text, to compare with a printed cover ----

    fun setBackground(uri: Uri?) {
        if (uri == null) {
            _state.update { it.copy(background = null) }
            return
        }
        viewModelScope.launch {
            try {
                val picture = withContext(Dispatchers.IO) { ImageTools.decode(context, uri, ImageTools.SCREEN_PIXELS) }
                _state.update { it.copy(background = picture) }
            } catch (e: PrintException) {
                _state.update { it.copy(error = e.error) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(error = PrintError.NotEnoughMemory) }
            }
        }
    }

    fun setPrintBackground(on: Boolean) = _state.update { it.copy(printBackground = on) }

    // ---- Results ----

    /** Prints the cover right away, in its exact size and in colour. */
    fun print(printer: Printer) = work {
        runs.printCover(_state.value.cover, printer, _state.value.document)
        _state.update { it.copy(printed = true) }
    }

    /** Opens the usual preview, for one or for several covers. */
    fun preview(covers: List<Cover>) = work {
        val document = store.document(covers)
        covers.forEach { store.keep(it) }
        _state.update { it.copy(ready = document.id) }
    }

    /** One thing at a time, so that a quick second tap does not print a second cover. */
    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = troubleOf(block)
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    fun parcel(): Parcel {
        val s = _state.value
        return Parcel(s.cover.fileName, listOf(FileChoice.PDF, FileChoice.PNG, FileChoice.JPG), s.policy, s.cover.text(CoverField.MOBILE)) { choice, target -> listOf(target("${s.cover.fileName}.${choice.extension}").also { write(s, choice, it) }) }
    }

    private suspend fun write(s: CoverState, choice: FileChoice, out: File) = withContext(Dispatchers.Default) {
        val behind = s.background.takeIf { s.printBackground }
        if (choice == FileChoice.PDF) CanvasPdf.write(listOf(store.painter.page(s.cover, behind)), out) else {
            val picture = store.painter.picture(s.cover, PICTURE_WIDTH, behind)
            out.outputStream().use { picture.compress(if (choice == FileChoice.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it) }
            picture.recycle()
        }
    }

    fun shown() = _state.update { it.copy(ready = null, printed = false, error = null) }

    private companion object {
        const val SAVE_MS = 350L
        const val MOST_STEPS = 50
        const val SAME_STEP_MS = 1_000L

        /** Three times the dots of the page, as the web version makes it. */
        const val PICTURE_WIDTH = 2382
    }
}
