package app.printnest.feature.hub

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.camera.Brought
import app.printnest.core.data.MessageStyle
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.SettingsRepository
import app.printnest.core.design.Op
import app.printnest.core.hub.Book
import app.printnest.core.hub.Client
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Found
import app.printnest.core.hub.Kept
import app.printnest.core.hub.LedgerSheet
import app.printnest.core.hub.Ledgers
import app.printnest.core.hub.Line
import app.printnest.core.hub.Money
import app.printnest.core.hub.Months
import app.printnest.core.hub.Paper
import app.printnest.core.hub.PaperKind
import app.printnest.core.hub.Source
import app.printnest.core.hub.Stage
import app.printnest.core.hub.Taken
import app.printnest.core.hub.Task
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.parts.LayoutChoice
import app.printnest.core.policy.ContactMatcher
import app.printnest.core.policy.Messages
import app.printnest.core.policy.Policy
import app.printnest.core.policy.PolicyKind
import app.printnest.core.policy.Tongue
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Turns
import app.printnest.core.ui.troubleOf
import app.printnest.hub.data.HubFiles
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.HubSettings
import app.printnest.hub.data.HubState
import app.printnest.hub.data.HubStore
import app.printnest.hub.data.HubSync
import app.printnest.hub.data.PolicyBook
import app.printnest.hub.data.newId
import app.printnest.hub.data.today
import app.printnest.print.service.Handover
import app.printnest.render.CanvasPage
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentImporter
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImportResult
import app.printnest.render.cover.CoverStore
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.design.DesignPainter
import app.printnest.render.design.DesignStore
import app.printnest.render.design.PhotoShelf
import app.printnest.render.design.Typefaces
import app.printnest.render.share.Outbox
import app.printnest.render.share.PhoneBook
import app.printnest.render.share.PictureSupply
import app.printnest.render.share.WhatsApp
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a page of the hub is doing right now. */
data class HubWork(
    val busy: Boolean = false, val error: PrintError? = null,
    /** Set once: a document that is ready to be printed, or a design that is ready to be changed. */
    val document: String? = null, val design: String? = null,
    /** Another app that is to be opened. */
    val open: Intent? = null,
    /** Something that worked and is worth saying. */
    val said: String = "",
)

/** Everything that the pages of the hub do. The records themselves live in [HubStore], so every page shows the same. */
@HiltViewModel
class HubViewModel @Inject constructor(
    saved: SavedStateHandle, @ApplicationContext private val context: Context, val store: HubStore, val files: HubFiles, private val prefs: HubPrefs, private val sync: HubSync, private val policies: PolicyBook, private val desk: PolicyDesk,
    private val importer: DocumentImporter, private val documents: DocumentStore, private val recents: RecentDao, private val outbox: Outbox, private val book: PhoneBook, private val designs: DesignStore, private val covers: CoverStore, private val app: SettingsRepository,
    private val handover: Handover, supplies: Set<@JvmSuppressWildcards PictureSupply>,
) : ViewModel(Mishaps.scope()) {
    /** The number behind the address of the page, for example of a client. */
    val id: String = saved.get<String>("id").orEmpty()
    val hub: StateFlow<HubState?> = store.state
    val settings: StateFlow<HubSettings> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, HubSettings())
    val syncing: StateFlow<Boolean> = sync.busy
    private val _work = MutableStateFlow(HubWork())
    val work: StateFlow<HubWork> = _work.asStateFlow()
    val supplies: List<PictureSupply> = supplies.sortedBy { it.searchable }
    val whatsApps: List<WhatsApp> = outbox.installed()

    /** How the words for customers are written, the same as in PrintNest itself. */
    val style: StateFlow<MessageStyle?> = app.messages.map { m -> if (m.sign == null) m.copy(sign = covers.open().chosen?.details.orEmpty()) else m }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch { store.open() }
    }

    fun seen() = _work.update { it.copy(document = null, design = null, open = null) }
    fun read() = _work.update { it.copy(error = null, said = "") }

    /** What was begun here is finished although the page is closed, so that nobody has to wait until pictures and policies are saved. */
    private val lasting = Mishaps.scope()
    private var gone = false

    override fun onCleared() {
        gone = true
    }

    private val turns = Turns(lasting) { busy -> _work.update { it.copy(busy = busy) } }

    /** One thing after the other. What goes wrong is said on the page. What makes no sense twice has a [name], so that two quick taps do it once. */
    private fun doing(name: String = "", block: suspend () -> Unit) {
        _work.update { it.copy(error = null, said = "") }
        turns.add(name) { troubleOf(block)?.let { error -> _work.update { it.copy(error = error) } } }
    }

    /** Whether PrintNest is on this phone as well, with things that can be taken over. */
    val printNest: Boolean = handover.giver != null

    fun askPrintNest(): Intent = handover.question()

    /** Brings over what was set up in PrintNest. The hub starts anew afterwards. */
    fun takeOver(file: Uri, name: String) = doing("take over") {
        prefs.change { it.copy(name = name.trim().ifEmpty { it.name }, welcomed = true) }
        handover.unpack(context.contentResolver.openInputStream(file) ?: throw IOException("The other app has given nothing"))
        handover.restart()
    }

    fun save(vararg records: Kept) = save(records.toList())

    fun save(records: List<Kept>) {
        lasting.launch { Mishaps.guard { store.save(records) } }
    }

    fun remove(vararg records: Kept) {
        lasting.launch {
            Mishaps.guard {
                store.remove(records.toList())
                records.filterIsInstance<Paper>().forEach { p ->
                    sync.bin(p)
                    files.delete(p.file)
                    hub.value?.client(p.client)?.takeIf { p.file.isNotEmpty() && it.photo == p.file }?.let { store.save(it.copy(photo = "")) }
                }
            }
        }
    }

    fun change(edit: (HubSettings) -> HubSettings) {
        lasting.launch { prefs.change(edit) }
    }

    fun syncNow() {
        lasting.launch { sync.run() }
    }

    // ---- Clients ----

    /** The people of the phone who fit [words] and are not clients yet. */
    suspend fun people(words: String): List<app.printnest.core.policy.Suggestion> {
        val known = hub.value?.clients.orEmpty().flatMap { it.phones }.map { ContactMatcher.ten(it) }.toSet()
        return ContactMatcher.search(words, book.people(), MOST_PEOPLE).filter { ContactMatcher.ten(it.number) !in known }
    }

    val contactsAllowed: Boolean get() = book.allowed

    /** Makes a client of a contact, with all of the numbers and with the photo. */
    fun fromContact(name: String, number: String, onMade: (String) -> Unit) = doing("contact") {
        val person = book.people().firstOrNull { p -> p.name == name && p.numbers.any { ContactMatcher.ten(it) == ContactMatcher.ten(number) } }
        val key = book.key(number)
        val photo = files.contactPhoto(key)?.let { files.keep(it) }.orEmpty()
        val client = Client(newId(), name.ifBlank { number }, phones = person?.numbers?.map { ContactMatcher.ten(it) }?.distinct() ?: listOf(number), photo = photo, contact = key)
        store.save(listOfNotNull(client, if (photo.isEmpty()) null else Paper(newId(), client.id, PaperKind.PHOTO, photo)))
        if (!gone) onMade(client.id)
    }

    /** Takes the photo from the contacts of the phone. */
    fun photoFromContacts(client: Client) = doing("photo of a contact") {
        val key = client.contact.ifEmpty { client.phones.firstNotNullOfOrNull { n -> book.key(n).ifEmpty { null } }.orEmpty() }
        val picture = files.contactPhoto(key)
        if (picture == null) throw PrintException(PrintError.ScannerProblem("There is no photo of this person in your contacts.", "Take a picture, or choose one from your photos."))
        setPhoto(client.copy(contact = key), picture)
    }

    fun setPhoto(client: Client, brought: Brought) = doing {
        setPhoto(client, bring(brought).firstOrNull() ?: return@doing)
    }

    private suspend fun setPhoto(client: Client, picture: Bitmap) = setPhoto(client, files.keep(picture))

    /** The photo is one of the papers as well. So it can be printed, and it goes to the computer like all others. */
    private suspend fun setPhoto(client: Client, name: String) {
        // Something else about the client may have been changed while the picture was on its way.
        val now = hub.value?.client(client.id) ?: client
        val old = hub.value?.papers.orEmpty().filter { it.client == now.id && now.photo.isNotEmpty() && it.file == now.photo }
        store.remove(old)
        old.forEach { sync.bin(it) }
        files.delete(now.photo)
        store.save(now.copy(photo = name, contact = now.contact.ifEmpty { client.contact }), Paper(newId(), now.id, PaperKind.PHOTO, name))
    }

    private suspend fun bring(brought: Brought): List<String> = brought.uris.map { files.keep(it) } + listOfNotNull(brought.picture?.let { files.keep(it) }) + brought.files.map { files.keep(Uri.fromFile(it)) }

    /** The entry of the phone's contacts, or a new one that is filled in already. */
    fun openContact(client: Client) = doing("open contact") {
        val key = client.contact.ifEmpty { client.phones.firstNotNullOfOrNull { n -> book.key(n).ifEmpty { null } }.orEmpty() }
        val place = if (book.allowed) files.contact(key) else null
        val intent = if (place != null) Intent(Intent.ACTION_VIEW, place) else Intent(ContactsContract.Intents.Insert.ACTION, ContactsContract.RawContacts.CONTENT_URI).setType(ContactsContract.RawContacts.CONTENT_TYPE)
            .putExtra(ContactsContract.Intents.Insert.NAME, client.name).putExtra(ContactsContract.Intents.Insert.PHONE, client.phones.firstOrNull().orEmpty()).putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, client.phones.getOrNull(1).orEmpty())
            .putExtra(ContactsContract.Intents.Insert.POSTAL, listOf(client.house, client.place, client.pin).filter { it.isNotBlank() }.joinToString(", ")).putExtra(ContactsContract.Intents.Insert.EMAIL, client.mail)
        if (place != null && client.contact.isEmpty()) store.save(client.copy(contact = key))
        _work.update { it.copy(open = intent) }
    }

    fun call(number: String) = _work.update { it.copy(open = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))) }

    /** Deletes a client with all papers. The policies stay for the renewals, but without a client. */
    fun removeClient(client: Client) {
        val state = hub.value ?: return
        remove(client, *state.papers.filter { it.client == client.id }.toTypedArray())
        save(state.contracts.filter { it.client == client.id }.map { it.copy(client = "") } + state.tasks.filter { it.client == client.id }.map { it.copy(client = "") })
    }

    // ---- Papers ----

    fun addPapers(client: Client, kind: PaperKind, brought: Brought) = doing {
        val names = bring(brought)
        // Front and back are often taken one after the other. The second picture is the other side then.
        store.save(names.mapIndexed { i, name -> Paper(newId(), client.id, if (i == 1) other(kind) else kind, name) })
    }

    private fun other(kind: PaperKind): PaperKind = when (kind) { PaperKind.RC_FRONT -> PaperKind.RC_BACK; PaperKind.AADHAAR_FRONT -> PaperKind.AADHAAR_BACK; else -> kind }

    /** Puts papers into a layout. It opens in the editor and stays with the client. */
    fun layout(client: Client, papers: List<Paper>, choice: LayoutChoice) = doing("layout") {
        val here = papers.filter { sync.fetch(it) }.mapNotNull { p -> files.file(p.file)?.takeIf { it.extension != "pdf" }?.let { p to it } }
        val made = designs.newId()
        val named = here.map { (paper, file) -> paper.kind.label to designs.addPhoto(made, file) }
        // Each picture goes to the place with its name, whatever the order. What has no place of its own fills the rest.
        val design = if (choice is LayoutChoice.Places) choice.template.on(choice.sheet).placed(named).let { (full, left) -> full.filled(left) } else choice.design(named.map { it.second to designs.aspect(made, it.second) })
        designs.save(made, design.copy(name = "${client.name}: " + here.map { it.first.kind.label.substringBefore(',') }.distinct().joinToString(" + ")))
        store.save(Paper(newId(), client.id, PaperKind.OTHER, "", LAYOUT + made))
        _work.update { it.copy(design = made) }
    }

    fun openLayout(design: String) = _work.update { it.copy(design = design) }

    /** Opens a paper in the usual preview, where it can be printed, read and sent. */
    fun printPapers(papers: List<Paper>) = doing("print") {
        val here = papers.filter { sync.fetch(it) }.mapNotNull { files.file(it.file) }
        if (here.isEmpty()) throw PrintException(PrintError.FileGone)
        val ids = here.map { f ->
            when (val result = importer.import(listOf(Uri.fromFile(f)))) {
                is ImportResult.Ready -> result.document.id
                is ImportResult.Failed -> throw PrintException(result.error)
                is ImportResult.Locked -> throw PrintException(PrintError.PasswordNeeded)
                is ImportResult.HandOff -> throw PrintException(PrintError.UnsupportedFile(result.name))
            }
        }
        _work.update { it.copy(document = ids.joinToString(",")) }
    }

    // ---- Policies ----

    /** Reads policies from PDFs and keeps books about them. */
    fun addPolicies(uris: List<Uri>, onMade: (String) -> Unit) = doing {
        var last = ""
        var unread = 0
        for (uri in uris) {
            val document = (importer.import(listOf(uri)) as? ImportResult.Ready)?.document
            val policy = document?.let { desk.policy(it.id) }
            if (document == null || policy == null) unread++ else {
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                last = policies.note(policy, document.id).id
            }
        }
        if (unread > 0) _work.update { it.copy(said = if (unread == uris.size) NO_POLICY else "$unread of ${uris.size} files are no policies that can be read.") }
        if (last.isNotEmpty() && uris.size == 1 && !gone) onMade(last)
    }

    suspend fun takeOver(news: List<Found>, source: Source): Taken = policies.takeOver(news.map { it.contract(newId(), System.currentTimeMillis(), source) }, source)

    /** Reads the page of a portal, and gives back what stands there. */
    fun readPage(read: suspend () -> List<Found>, onRead: (List<Found>) -> Unit) = doing("read") { read().let { if (!gone) onRead(it) } }

    fun mark(contract: Contract, stage: Stage) = save(contract.copy(stage = stage, told = if (stage == Stage.TOLD) today() else contract.told))

    fun setStyle(value: MessageStyle) {
        lasting.launch { app.setMessages(value) }
    }

    fun words(contract: Contract, style: MessageStyle): String = Messages.reminder(policyOf(contract), today(), if (style.malayalam) Tongue.MALAYALAM else Tongue.ENGLISH, style.sign.orEmpty())

    /** Opens the chat with the customer. The reminder stands in its field, and the user sends it. */
    fun remind(contract: Contract, app: WhatsApp, number: String, text: String) {
        mark(contract, Stage.TOLD)
        _work.update { it.copy(open = outbox.chat(app, number, text)) }
    }

    fun chat(app: WhatsApp, number: String) = _work.update { it.copy(open = outbox.chat(app, number, "")) }

    fun calendar(contract: Contract, before: Int) {
        val end = contract.end ?: return
        val (title, text) = Messages.event(policyOf(contract))
        _work.update { it.copy(open = outbox.calendar(title, text, end.plusDays(-before))) }
    }

    private fun policyOf(c: Contract) = Policy(insurer = c.insurer, kind = if (c.vehicle.isNotEmpty()) PolicyKind.VEHICLE else PolicyKind.OTHER, number = c.number, name = c.name, vehicle = c.vehicle, start = c.start, expiry = c.end, amount = if (c.amount > 0) Money.show(c.amount) else "", type = c.type)

    // ---- Jobs ----

    fun tick(task: Task) {
        lasting.launch { Mishaps.guard { store.tick(task.id) } }
    }

    // ---- Books ----

    fun saveLine(line: Line) {
        val state = hub.value ?: return
        val page = Ledgers.page(state.lines, line.book, Months.parse(line.month) ?: Months.of(today()))
        save(if (line.place == 0) line.copy(place = Ledgers.nextPlace(page)) else line)
    }

    fun moveLine(line: Line, by: Int) {
        val state = hub.value ?: return
        val page = Ledgers.page(state.lines, line.book, Months.parse(line.month) ?: return)
        save(Ledgers.moved(page, line, page.indexOfFirst { it.id == line.id } + by, System.currentTimeMillis()))
    }

    /** Draws pages of a book and opens them in the usual preview. */
    fun printBook(book: Book, months: List<Months>, year: Boolean = false, empty: Boolean = false) = doing("print") {
        val state = store.open()
        val faces = Typefaces.of(context)
        val pen = android.graphics.Paint().apply { textSize = MEASURE }
        val sheet = LedgerSheet { t, face -> pen.typeface = faces[face]; pen.measureText(t) / MEASURE }
        val pages: List<List<Op>> = when {
            year -> listOf(sheet.year(book, Ledgers.year(state.lines, book.id, months.max())))
            else -> months.sorted().flatMap { m -> sheet.month(book, m, if (empty) emptyList() else Ledgers.page(state.lines, book.id, m), if (empty) emptyList() else Ledgers.remarks(state.lines, book.id, m), Ledgers.before(state.lines, book.id, m), empty) }
        }
        val painter = DesignPainter(faces, PhotoShelf(context, { File(it) }, 1))
        val title = "${book.title} " + if (year) "${months.max().year}" else if (months.size == 1) months[0].title else "${months.min().title} - ${months.max().title}"
        val document = documents.create(title, DocumentKind.CREATED) { out -> CanvasPdf.write(pages.map { ops -> CanvasPage(A4_WIDE, A4_HIGH) { canvas -> painter.draw(canvas, ops, PT_PER_MM) } }, out) }
        _work.update { it.copy(document = document.id) }
    }

    suspend fun styleNow(): MessageStyle = app.messages.first()

    companion object {
        /** Before the number of a design in the title of a paper: the A4 page that was made from the papers of a client. */
        const val LAYOUT = "layout:"
        private const val MOST_PEOPLE = 24
        private const val MEASURE = 100f
        private const val A4_WIDE = 595.28f
        private const val A4_HIGH = 841.89f
        private const val PT_PER_MM = 72f / 25.4f
        private const val NO_POLICY = "No policy was recognised in this file. You can still add it by hand."
    }
}
