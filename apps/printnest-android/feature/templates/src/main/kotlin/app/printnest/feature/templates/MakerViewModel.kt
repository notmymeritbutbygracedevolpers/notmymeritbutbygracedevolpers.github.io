package app.printnest.feature.templates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.SettingsRepository
import app.printnest.core.data.UsualPaper
import app.printnest.core.design.Bag
import app.printnest.core.design.Json
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.render.CanvasPage
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.ImageEdit
import app.printnest.render.ImageTools
import app.printnest.render.create.CardDesign
import app.printnest.render.create.CardDetails
import app.printnest.render.create.CodeKind
import app.printnest.render.create.ContactRow
import app.printnest.render.create.Creations
import app.printnest.render.create.LabelLayout
import app.printnest.render.create.LabelLook
import app.printnest.render.create.LabelText
import app.printnest.render.create.PostcardDesign
import app.printnest.render.create.RuledKind
import app.printnest.render.create.Stationery
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Maker(val id: String) {
    CARDS("cards"), LABELS("labels"), POSTCARD("postcard"), PAPER("paper"), BANNER("banner"), CONTACTS("contacts"),
}

data class Contact(val id: Long, val row: ContactRow, val chosen: Boolean = true)

data class MakerState(
    val maker: Maker,
    val picture: Bitmap? = null,
    val paper: PaperSize = Papers.A4,
    val color: Int = Color.rgb(0, 113, 158),
    val copies: Int = 8,
    val busy: Boolean = false,
    val error: PrintError? = null,
    val ready: String? = null,
    val card: CardDetails = CardDetails(),
    val cardDesign: CardDesign = CardDesign.BAND,
    val postcard: PostcardDesign = PostcardDesign.FULL,
    val title: String = "",
    val message: String = "",
    val ruled: RuledKind = RuledKind.LINES,
    val code: CodeKind = CodeKind.QR,
    val layout: LabelLayout = LabelLayout.ALL.first(),
    val fillSheet: Boolean = true,
    val labels: LabelLook = LabelLook(),
    val contacts: List<Contact>? = null,
) {
    /** True when there is enough to draw. */
    val complete: Boolean
        get() = when (maker) {
            Maker.CARDS -> card.name.isNotBlank()
            Maker.LABELS -> entries.isNotEmpty() && badEntry == null
            Maker.BANNER -> title.isNotBlank()
            Maker.CONTACTS -> contacts.orEmpty().any { it.chosen }
            Maker.POSTCARD, Maker.PAPER -> true
        }
    val entries: List<String> get() = message.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** The first label text that the chosen barcode cannot hold. */
    val badEntry: String? get() = if (code == CodeKind.NONE) null else entries.map(LabelText::of).firstOrNull { !Stationery.canEncode(it.code, code) }?.code
}

@HiltViewModel
class MakerViewModel @Inject constructor(
    saved: SavedStateHandle, @ApplicationContext private val context: Context, private val documents: DocumentStore, private val recents: RecentDao, private val prefs: SettingsRepository,
) : ViewModel(Mishaps.scope()) {
    private val maker = Maker.entries.firstOrNull { it.id == saved.get<String>("type") } ?: Maker.CARDS
    private val _state = MutableStateFlow(
        MakerState(maker, paper = if (maker == Maker.POSTCARD) Papers.POSTCARD else UsualPaper.here(), copies = if (maker == Maker.CARDS) 10 else 8),
    )
    val state: StateFlow<MakerState> = _state.asStateFlow()

    init {
        if (maker == Maker.CARDS) viewModelScope.launch { rememberCard() }
    }

    /** Brings back the card of the last time, and keeps what is typed from now on. */
    private suspend fun rememberCard() {
        Bag.of(prefs.ownCard.first())?.let { b ->
            val old = CardDetails(b.text("name"), b.text("role"), b.text("organisation"), b.text("phone"), b.text("email"), b.text("website"), b.text("address"))
            _state.update { if (it.card == CardDetails()) it.copy(card = old, cardDesign = b.choice("design", it.cardDesign), color = b.int("color", it.color)) else it }
        }
        state.map { Triple(it.card, it.cardDesign, it.color) }.distinctUntilChanged().drop(1).collectLatest { (c, design, color) ->
            delay(TYPING_MS)
            prefs.setOwnCard(
                Json.write(mapOf("name" to c.name, "role" to c.role, "organisation" to c.organisation, "phone" to c.phone, "email" to c.email, "website" to c.website, "address" to c.address, "design" to design.name, "color" to color)),
            )
        }
    }

    fun change(edit: (MakerState) -> MakerState) = _state.update(edit)

    fun choose(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            val error = troubleOf {
                val loaded = withContext(Dispatchers.IO) { ImageTools.decode(context, uri, ImageTools.PRINT_PIXELS / 2) }
                _state.update { it.copy(picture = loaded) }
            }
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    fun turn() {
        val picture = _state.value.picture ?: return
        viewModelScope.launch {
            val turned = withContext(Dispatchers.Default) { ImageTools.apply(picture.copy(Bitmap.Config.ARGB_8888, false), ImageEdit(quarterTurns = 1)) }
            _state.update { it.copy(picture = turned) }
        }
    }

    fun removePicture() = _state.update { it.copy(picture = null) }

    /** Only called after the person has allowed access to contacts, from the contacts screen. */
    fun loadContacts() {
        if (_state.value.contacts != null) return
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { shielded({ PrintException(PrintError.PermissionMissing("your contacts"), it) }) { readContacts() } }
                _state.update { it.copy(contacts = list) }
            } catch (e: PrintException) {
                _state.update { it.copy(contacts = emptyList(), error = e.error) }
            }
        }
    }

    private fun readContacts(): List<Contact> {
        val phones = LinkedHashMap<Long, MutableList<String>>()
        val names = HashMap<Long, String>()
        val emails = HashMap<Long, String>()
        val phone = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val phoneColumns = arrayOf(ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        context.contentResolver.query(phone, phoneColumns, null, null, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED")?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                names[id] = c.getString(1).orEmpty()
                val number = c.getString(2).orEmpty()
                val list = phones.getOrPut(id) { ArrayList() }
                if (list.none { it.filter(Char::isDigit) == number.filter(Char::isDigit) }) list += number
            }
        }
        val email = ContactsContract.CommonDataKinds.Email.CONTENT_URI
        context.contentResolver.query(email, arrayOf(ContactsContract.CommonDataKinds.Email.CONTACT_ID, ContactsContract.CommonDataKinds.Email.ADDRESS), null, null, null)?.use { c ->
            while (c.moveToNext()) emails.putIfAbsent(c.getLong(0), c.getString(1).orEmpty())
        }
        return phones.map { (id, numbers) -> Contact(id, ContactRow(names[id].orEmpty(), numbers, emails[id].orEmpty())) }
    }

    private fun pages(s: MakerState): List<CanvasPage> = when (s.maker) {
        Maker.CARDS -> Creations.businessCards(s.card, s.cardDesign, s.color, s.copies, s.paper)
        Maker.LABELS -> Stationery.labels(s.entries, s.layout, s.code, s.fillSheet, Papers.A4, s.labels)
        Maker.POSTCARD -> Creations.postcard(s.picture, s.title, s.message, s.postcard, s.color, s.paper)
        Maker.PAPER -> Stationery.ruled(s.ruled, s.color, s.title, s.paper)
        Maker.BANNER -> Creations.banner(s.title, s.paper, s.color)
        Maker.CONTACTS -> Creations.contacts(s.contacts.orEmpty().filter { it.chosen }.map { it.row }, s.title.ifBlank { "Contacts" }, s.paper, s.color)
    }

    /** The first page, drawn by the same code that makes the PDF. */
    suspend fun preview(s: MakerState): Bitmap? = withContext(Dispatchers.Default) {
        if (!s.complete) return@withContext null
        val page = pages(s).firstOrNull() ?: return@withContext null
        val scale = PREVIEW_PX / maxOf(page.widthPt, page.heightPt)
        val bitmap = Bitmap.createBitmap((page.widthPt * scale).roundToInt(), (page.heightPt * scale).roundToInt(), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        page.draw(canvas)
        bitmap
    }

    fun finish(title: String) {
        val s = _state.value
        if (!s.complete || s.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = troubleOf {
                val document = documents.create(title, DocumentKind.CREATED) { CanvasPdf.write(pages(s), it) }
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                _state.update { it.copy(ready = document.id) }
            }
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    fun shown() = _state.update { it.copy(ready = null, error = null) }

    private companion object {
        const val PREVIEW_PX = 1100f

        /** After the last letter, so that not every letter is written to the phone by itself. */
        const val TYPING_MS = 300L
    }
}
