package app.printnest.feature.preview

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.PrinterRepository
import app.printnest.core.data.SettingsRepository
import app.printnest.core.data.UsualPaper
import app.printnest.core.model.ColorMode
import app.printnest.core.model.Duplex
import app.printnest.core.model.LayoutEngine
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PageRange
import app.printnest.core.model.PageRangeResult
import app.printnest.core.model.PageTicks
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.PrintHabits
import app.printnest.core.model.PrintPart
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.SheetSide
import app.printnest.core.model.SizePt
import app.printnest.core.model.SupportedOptions
import app.printnest.core.model.withoutEnding
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.Parcel
import app.printnest.core.policy.ContactMatcher
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.Policy
import app.printnest.core.policy.PolicyKind
import app.printnest.core.policy.Suggestion
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.print.service.ActivePrinter
import app.printnest.print.service.DocumentActions
import app.printnest.print.service.PrintRuns
import app.printnest.print.service.PrintWish
import app.printnest.print.service.PrintWishes
import app.printnest.print.service.RunCover
import app.printnest.print.service.RunPart
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PhotoInbox
import app.printnest.render.PreparedDocument
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.cover.CoverStore
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.cover.PolicyStep
import app.printnest.render.share.PhoneBook
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Everything that is set for one document of the job. */
private class Slot(val document: PreparedDocument, val pages: PdfPages, val photoCount: Int) {
    var settings = PrintSettings()
    var parts: List<PrintPart> = emptyList()
    var policy: Policy? = null
    var cover: Cover? = null
    var withCover = false
    var likely: List<Suggestion> = emptyList()

    /** Pages that come in black and white although the job is in colour. */
    var mono: Set<Int> = emptySet()

    /** What a customer of the print desk has asked for. */
    var wish: PrintWish? = null

    /** Takes over a way of printing with everything that belongs to it. */
    fun use(idea: List<PrintPart>) {
        parts = idea.map { it.copy(mono = "") }
        mono = idea.firstOrNull { it.mono.isNotBlank() }?.let { PageTicks.pages(it.mono, pages.sizes.size) }.orEmpty()
    }
    var ideas: List<List<PrintPart>> = emptyList()

    /** The words are still being read. Only they tell whether this is a policy, and how papers like it are printed. */
    var unread = true
}

data class PreviewState(
    val loading: Boolean = true,
    /** The documents that are printed together. Most of the time there is only one. */
    val documents: List<PreparedDocument> = emptyList(),
    val current: Int = 0,
    val error: PrintError? = null,
    val printers: List<Printer> = emptyList(),
    val printer: Printer? = null,
    val settings: PrintSettings = PrintSettings(),
    val options: SupportedOptions = SupportedOptions.forPrinter(null, Papers.A4),
    val sides: List<SheetSide> = emptyList(),
    val pageSizes: List<SizePt> = emptyList(),
    val rangeError: PageRangeResult.Invalid? = null,
    /** More than one way in one go, for example one copy in colour and two in black and white. Empty for the simple way. */
    val parts: List<PrintPart> = emptyList(),
    val ideas: List<List<PrintPart>> = emptyList(),
    /** Pages that the user wants in black and white among the colour ones. */
    val mono: Set<Int> = emptySet(),
    val policy: Policy? = null,
    val cover: Cover? = null,
    val withCover: Boolean = false,
    /** Contacts that could be the customer, while the phone number on the cover is not complete. */
    val likely: List<Suggestion> = emptyList(),
    val busy: Boolean = false,
    /** True for the moment until it is known what kind of paper this is. Whoever printed earlier would get one copy instead of the usual ones. */
    val reading: Boolean = false,
    /** Set once after the jobs have been queued. */
    val sent: Boolean = false,
    val savedPdf: Boolean = false,
    /** Photos that can be opened on the photo page. */
    val photoCount: Int = 0,
) {
    val document: PreparedDocument? get() = documents.getOrNull(current)
    val ticked: Set<Int> get() = PageTicks.pages(settings.pageRange, pageSizes.size)

    /** Whether anything is printed in colour at all. */
    val hasColor: Boolean get() = if (parts.isEmpty()) settings.color == ColorMode.COLOR else parts.any { it.color == ColorMode.COLOR }

    /** All ways in which this document is printed, with the pages that come in black and white. */
    val ways: List<PrintPart> get() = parts.ifEmpty { listOf(PrintPart(settings.copies, settings.color, settings.pageRange)) }.map { if (it.color == ColorMode.COLOR && mono.isNotEmpty()) it.copy(mono = PageTicks.exactly(mono)) else it }

    /** The pages that really come out in black and white. A page that shares its sheet with a colour page is not among them. */
    val grey: Set<Int>
        get() {
            if (!hasColor) return pageSizes.indices.toSet()
            if (mono.isEmpty() || rangeError != null) return emptySet()
            return PrintPart(1, ColorMode.COLOR, mono = PageTicks.exactly(mono)).runs(settings, pageSizes.size).filter { it.color == ColorMode.MONO }.flatMap { PageTicks.pages(it.pages.ifBlank { settings.pageRange }, pageSizes.size) }.toSet()
        }

    /** Paper that this document needs. */
    val sheetCount: Int
        get() {
            val once = if (settings.duplex == Duplex.NONE) sides.size else (sides.size + 1) / 2
            return (if (parts.isEmpty()) once * settings.copies else parts.sumOf { once * it.copies }) + if (withCover && cover != null) 1 else 0
        }
    val canPrint: Boolean get() = printer != null && sides.isNotEmpty() && !busy && !reading
}

@HiltViewModel
class PreviewViewModel @Inject constructor(
    private val saved: SavedStateHandle,
    private val documents: DocumentStore,
    private val importer: DocumentImporter,
    private val printers: PrinterRepository,
    private val runs: PrintRuns,
    private val actions: DocumentActions,
    private val active: ActivePrinter,
    private val inbox: PhotoInbox,
    private val policies: PolicyDesk,
    private val covers: CoverStore,
    private val prefs: SettingsRepository,
    private val book: PhoneBook,
    private val wishes: PrintWishes,
) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(PreviewState())
    val state: StateFlow<PreviewState> = _state.asStateFlow()
    private val slots = ArrayList<Slot>()
    private val slot: Slot? get() = slots.getOrNull(_state.value.current)
    private var picked = false
    private val drawing = Mutex()
    private val cache = object : LruCache<String, Bitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    val painter get() = covers.painter

    init {
        viewModelScope.launch {
            val ids = saved.get<ArrayList<String>>("ids") ?: checkNotNull(saved.get<String>("id")).split(',')
            ids.forEach { load(it) }
            _state.update { it.copy(loading = false, error = if (slots.isEmpty()) it.error ?: PrintError.FileGone else null) }
            if (slots.isNotEmpty()) {
                val now = active.printer.first()
                _state.update { it.copy(printer = now) }
                slots.forEach { usual(it, now) }
                show(0)
            }
        }
        viewModelScope.launch { combine(printers.printers, active.printer, ::Pair).collect { (list, now) -> follow(list, now) } }
        // The studio may correct a cover while this page waits below it.
        viewModelScope.launch {
            covers.drafts.collect { drafts ->
                slots.forEach { s -> if (s.policy != null) s.cover = drafts[s.document.id] ?: s.cover }
                slot?.let { s -> _state.update { it.copy(cover = s.cover) } }
            }
        }
    }

    /** Uses the printer on the cable, or the default one, until the user picks another one on this screen. */
    private fun follow(list: List<Printer>, now: Printer?) {
        _state.update { it.copy(printers = list) }
        if (_state.value.loading) return
        val current = _state.value.printer
        val still = list.firstOrNull { it.id == current?.id }
        when {
            still == null || (!picked && still.id != now?.id) -> use(now)
            still != current -> {
                _state.update { it.copy(printer = still) }
                apply(_state.value.settings)
            }
        }
    }

    // ---- Documents ----

    private suspend fun load(id: String) {
        val error = troubleOf {
            val document = withContext(Dispatchers.IO) { documents.load(id) } ?: throw PrintException(PrintError.FileGone)
            val fresh = withContext(Dispatchers.IO) { Slot(document, PdfPages.open(documents.pdf(id)), documents.photos(id).size) }
            fresh.wish = wishes.of(id)?.also { w -> fresh.settings = fresh.settings.copy(copies = w.copies) }
            slots += fresh
            _state.update { s -> s.copy(documents = slots.map { it.document }) }
            viewModelScope.launch { if (fresh.wish == null) recognise(fresh) else known(fresh) }
            viewModelScope.launch {
                // A file with very much text does not keep anybody from printing.
                delay(PATIENCE)
                known(fresh)
            }
        }
        if (error != null) _state.update { it.copy(error = error) }
    }

    /** One thing at a time. The sign that something is being done always goes away again, and what went wrong is said. */
    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = troubleOf(block)
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    /** A policy gets its usual copies and its cover without a question. Other papers get what was done with papers like them before. */
    private suspend fun recognise(slot: Slot) {
        if (slot.document.kind == DocumentKind.CREATED || slot.document.kind == DocumentKind.PHOTO) return known(slot)
        val policy = policies.policy(slot.document.id)
        val habits = PrintHabits.suggest(prefs.printHabits.first(), kinds(policy, slot.pages.sizes.size), slot.pages.sizes.size)
        slot.policy = policy
        if (policy != null) {
            slot.cover = policies.cover(policy, slot.document.id)
            slot.withCover = true
            slot.use(habits.firstOrNull() ?: USUAL_POLICY)
            slot.ideas = (habits + listOf(USUAL_POLICY)).distinct().take(3)
        } else {
            slot.ideas = habits.filter { it != listOf(PrintPart(1, ColorMode.COLOR)) }
        }
        slot.unread = false
        if (this.slot === slot) show(_state.value.current)
        suggest(slot)
    }

    /** From now on the button for printing is there. */
    private fun known(slot: Slot) {
        slot.unread = false
        if (this.slot === slot) _state.update { it.copy(reading = false) }
    }

    /** Looks for the customer among the contacts, because insurers hide most digits of the phone number. */
    private suspend fun suggest(slot: Slot) {
        val policy = slot.policy ?: return
        if (slot.cover?.phoneMissing != true) return
        slot.likely = ContactMatcher.rank(policy, book.people(), LIKELY)
        if (this.slot === slot) _state.update { it.copy(likely = slot.likely) }
    }

    /** Puts the phone number of [person] on the cover of the document in front. */
    fun pick(person: Suggestion) {
        val s = slot ?: return
        s.cover?.let { covers.draft(s.document.id, it.with(CoverField.MOBILE, CoverFiller.mobile(ContactMatcher.ten(person.number)))) }
    }

    private fun kinds(policy: Policy?, pages: Int) = PrintHabits.kinds(if (policy == null) "" else "${policy.insurer}/${if (policy.kind == PolicyKind.HEALTH) "health policy" else "policy"}", pages)

    /** Adds another document to the same job. */
    fun add(uris: List<Uri>) {
        if (uris.isEmpty()) return
        work {
            for (uri in uris) when (val result = importer.import(listOf(uri))) {
                is ImportResult.Ready -> {
                    load(result.document.id)
                    slots.lastOrNull()?.let { usual(it, _state.value.printer) }
                }
                is ImportResult.Failed -> _state.update { it.copy(error = result.error) }
                is ImportResult.Locked -> _state.update { it.copy(error = PrintError.PasswordNeeded) }
                is ImportResult.HandOff -> _state.update { it.copy(error = PrintError.UnsupportedFile(result.name)) }
            }
            keepIds()
            show(slots.lastIndex)
        }
    }

    fun remove(index: Int) {
        if (slots.size < 2 || index !in slots.indices) return
        slots.removeAt(index).pages.close()
        keepIds()
        _state.update { s -> s.copy(documents = slots.map { it.document }) }
        show(_state.value.current.coerceAtMost(slots.lastIndex))
    }

    private fun keepIds() {
        saved["ids"] = ArrayList(slots.map { it.document.id })
    }

    /** Brings a document with everything that is set for it to the front. */
    fun show(index: Int) {
        val s = slots.getOrNull(index) ?: return
        _state.update { it.copy(current = index, photoCount = s.photoCount, parts = s.parts, mono = s.mono, ideas = s.ideas, policy = s.policy, cover = s.cover, withCover = s.withCover, likely = s.likely, reading = s.unread, pageSizes = s.pages.sizes) }
        apply(s.settings)
    }

    // ---- Settings ----

    /** The user picks a printer. From now on this screen stays with it. */
    fun choose(printer: Printer) {
        picked = true
        use(printer)
    }

    private fun use(printer: Printer?) {
        _state.update { it.copy(printer = printer) }
        slots.forEach { usual(it, printer) }
        slot?.let { apply(it.settings) }
    }

    /** Brings back the settings last used with a printer. Pages that were made for one paper size keep that size. */
    private fun usual(slot: Slot, printer: Printer?) {
        val usual = printer?.lastSettings ?: PrintSettings(paper = UsualPaper.here())
        val base = if (madeHere(slot)) slot.pages.sizes.firstOrNull()?.let { usual.asMade(it, printer?.capabilities?.papers.orEmpty()) } ?: usual else usual
        val same = base.copy(copies = slot.settings.copies, pageRange = slot.settings.pageRange)
        slot.settings = slot.wish?.let { same.copy(color = it.color, duplex = if (it.twoSided) Duplex.LONG_EDGE else Duplex.NONE) } ?: same
    }

    private fun madeHere(slot: Slot): Boolean = slot.document.kind == DocumentKind.CREATED

    /** Hands the photos of this document to the photo page. */
    fun passPhotos() = inbox.put(slot?.let { documents.photos(it.document.id).map(Uri::fromFile) }.orEmpty())

    fun change(edit: (PrintSettings) -> PrintSettings) = apply(edit(_state.value.settings))
    fun tick(page: Int) = change { it.copy(pageRange = PageTicks.toggle(it.pageRange, page, _state.value.pageSizes.size)) }
    fun tickOnly(pages: Collection<Int>) = change { it.copy(pageRange = if (pages.isEmpty()) it.pageRange else PageTicks.text(pages.sorted(), _state.value.pageSizes.size)) }

    fun setParts(parts: List<PrintPart>) {
        // One part alone is the simple way again.
        val next = if (parts.size == 1 && _state.value.policy == null) emptyList() else parts
        slot?.parts = next
        _state.update { it.copy(parts = next) }
        if (next.isEmpty()) parts.firstOrNull()?.let { p -> change { it.copy(copies = p.copies, color = p.color) } }
    }

    /** The same way as last time, with one tap. */
    fun useIdea(idea: List<PrintPart>) {
        val s = slot ?: return
        s.use(idea)
        _state.update { it.copy(mono = s.mono) }
        setParts(s.parts)
    }

    /** Which pages come in colour and which in black and white. In a job without colour the first page that gets some brings the colour, and the others stay as they were. */
    fun paint(pages: Collection<Int>, color: Boolean) {
        val s = slot ?: return
        val now = _state.value
        val all = now.pageSizes.indices.toSet()
        val next = (if (now.hasColor) s.mono else all).let { if (color) it - pages.toSet() else it + pages }
        val nothing = next.containsAll(all)
        s.mono = if (nothing) emptySet() else next
        _state.update { it.copy(mono = s.mono) }
        val mode = if (nothing) ColorMode.MONO else ColorMode.COLOR
        if (now.parts.isEmpty()) change { it.copy(color = mode) } else if (nothing || !now.hasColor) setParts(now.parts.mapIndexed { i, p -> if (nothing || i == 0) p.copy(color = mode) else p })
    }

    /** Looks at every page and leaves the colour only to those that have some. */
    fun colorWhereNeeded() = work {
        val s = slot ?: return@work
        val plain = withContext(Dispatchers.IO) {
            s.pages.sizes.indices.filter { i ->
                val small = drawing.withLock { SheetRenderer.preview(s.pages, PdfOutput.wholePage(i, s.pages.sizes[i]), LOOK_WIDTH, PreviewLook.Color) }
                !hasColor(small).also { small.recycle() }
            }
        }
        if (slot === s) {
            paint(s.pages.sizes.indices.toList(), color = true)
            if (plain.isNotEmpty()) paint(plain, color = false)
        }
    }

    /** A few coloured dots come from the edges of letters. Only more than that is colour. */
    private fun hasColor(picture: Bitmap): Boolean {
        val dots = IntArray(picture.width * picture.height)
        picture.getPixels(dots, 0, picture.width, 0, 0, picture.width, picture.height)
        val colored = dots.count { c -> val r = c ushr 16 and 0xFF; val g = c ushr 8 and 0xFF; val b = c and 0xFF; maxOf(r, g, b) - minOf(r, g, b) > COLORFUL }
        return colored > dots.size / SPOTS
    }

    fun setWithCover(on: Boolean) {
        slot?.withCover = on
        _state.update { it.copy(withCover = on) }
    }

    private fun apply(wanted: PrintSettings) {
        val printer = _state.value.printer
        val settings = SupportedOptions.forPrinter(printer, wanted.paper).constrain(wanted)
        val options = SupportedOptions.forPrinter(printer, settings.paper)
        val sizes = slot?.pages?.sizes.orEmpty()
        val range = PageRange.parse(settings.pageRange, sizes.size) as? PageRangeResult.Invalid
        val sides = if (range == null) LayoutEngine.layout(sizes, settings) else _state.value.sides
        slot?.settings = settings
        _state.update { it.copy(settings = settings, options = options, sides = sides, rangeError = range) }
    }

    // ---- Pictures ----

    /** One side as a picture. The same layout and renderer are used for printing. */
    suspend fun render(index: Int, widthPx: Int): Bitmap? = _state.value.sides.getOrNull(index)?.let { draw(it, widthPx) }

    /** One page of the document itself, whether it is ticked or not. */
    suspend fun page(index: Int, widthPx: Int): Bitmap? = _state.value.pageSizes.getOrNull(index)?.let { draw(PdfOutput.wholePage(index, it), widthPx) }

    private suspend fun draw(side: SheetSide, widthPx: Int): Bitmap? {
        val s = _state.value
        val document = slot ?: return null
        val look = when {
            s.printer?.capabilities?.isThermal == true || (s.printer?.capabilities?.language == PageLanguage.PCL && s.printer.capabilities.color.not()) -> PreviewLook.OneBit(s.settings.dither, s.settings.threshold)
            // With several parts the preview shows colour as soon as one of them has it.
            side.placements.isNotEmpty() && s.grey.let { grey -> side.placements.all { it.pageIndex in grey } } -> PreviewLook.Grey
            else -> PreviewLook.Color
        }
        val key = "${document.document.id}|$widthPx|${side.hashCode()}|${look.hashCode()}"
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            drawing.withLock {
                cache[key] ?: try {
                    SheetRenderer.preview(document.pages, side, widthPx, look).also { cache.put(key, it) }
                } catch (_: IOException) {
                    // The screen was closed while this page was waiting for its turn.
                    null
                } catch (_: OutOfMemoryError) {
                    // The page stays empty for now. The pictures that are not on the screen make room for the next try.
                    cache.evictAll()
                    null
                }
            }
        }
    }

    // ---- Results ----

    /** Prints all documents, each part of them as a job of its own. The covers wait until the papers are out. */
    fun print() {
        val s = _state.value
        val printer = s.printer ?: return
        val document = s.document ?: return
        work {
            val parts = slots.flatMap { slot ->
                val remember = if (madeHere(slot)) slot.settings.withoutPageSetup(printer.lastSettings) else slot.settings
                if (slot.parts.isEmpty() && slot.mono.isEmpty()) listOf(RunPart(slot.document, slot.settings, remember)) else {
                    ways(slot).flatMap { it.runs(slot.settings, slot.pages.sizes.size) }
                        .map { p -> RunPart(slot.document, SupportedOptions.forPrinter(printer, slot.settings.paper).constrain(p.applyTo(slot.settings).copy(pageRange = p.pages.ifBlank { slot.settings.pageRange })), remember) }
                }
            }
            runs.start(document.title, printer, parts, slots.filter { it.withCover }.mapNotNull { s -> s.cover?.let { RunCover(s.document.id, it) } })
            slots.forEach { if (it.policy != null) policies.tell(PolicyStep.PRINTED, it.document.id) }
            slots.forEach { slot ->
                if (!madeHere(slot)) prefs.learn(kinds(slot.policy, slot.pages.sizes.size), ways(slot))
            }
            _state.update { it.copy(sent = true) }
        }
    }

    private fun ways(slot: Slot): List<PrintPart> = PreviewState(settings = slot.settings, parts = slot.parts, mono = slot.mono).ways

    fun savePdf(target: Uri) {
        val s = _state.value
        val document = s.document ?: return
        work {
            actions.savePdf(document, s.settings, target)
            _state.update { it.copy(savedPdf = true) }
        }
    }

    /** True once, when the page was opened to send the document and not to print it. */
    fun sendFirst(): Boolean = saved.remove<String>("then") == "send"

    /** The document for the sheet that saves and sends. */
    suspend fun parcel(): Parcel? {
        val document = _state.value.document ?: return null
        val name = document.title.withoutEnding().ifBlank { "document" }
        val text = if (document.kind == DocumentKind.PHOTO) "" else policies.text(document.id)
        return Parcel(document.title, listOf(FileChoice.PDF), policies.corrected(document.id), text, document.id) { _, target -> listOf(target("$name.pdf").also { documents.pdf(document.id).copyTo(it, overwrite = true) }) }
    }

    fun systemPrint(context: Context) {
        _state.value.document?.let { actions.systemPrint(context, it) }
    }

    fun messageShown() = _state.update { it.copy(savedPdf = false, sent = false, error = if (it.document != null) null else it.error) }

    override fun onCleared() {
        slots.forEach { it.pages.close() }
    }

    private companion object {
        const val CACHE_KB = 56 * 1024
        const val LIKELY = 3
        const val PATIENCE = 6_000L
        const val LOOK_WIDTH = 160
        const val COLORFUL = 38
        const val SPOTS = 400

        /** One for the customer in colour, two in black and white for the files. */
        val USUAL_POLICY = listOf(PrintPart(1, ColorMode.COLOR), PrintPart(2, ColorMode.MONO))
    }
}
