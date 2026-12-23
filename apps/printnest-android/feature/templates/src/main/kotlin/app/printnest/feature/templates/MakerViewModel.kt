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
import app.printnest.core.data.UsualPaper
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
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
import app.printnest.render.create.PassportSize
import app.printnest.render.create.PostcardDesign
import app.printnest.render.create.RuledKind
import app.printnest.render.create.Stationery
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Maker(val id: String) {
    PASSPORT("passport"), ID_CARD("idcard"), CARDS("cards"), CALENDAR("calendar"), LABELS("labels"), POSTCARD("postcard"), PAPER("paper"), BANNER("banner"), CONTACTS("contacts"),
}

data class Contact(val id: Long, val row: ContactRow, val chosen: Boolean = true)

data class MakerState(
    val maker: Maker,
    val pictures: List<Bitmap> = emptyList(),
    val paper: PaperSize = Papers.A4,
    val color: Int = Color.rgb(0, 113, 158),
    val copies: Int = 8,
    val busy: Boolean = false,
    val error: PrintError? = null,
    val ready: String? = null,
    val passport: PassportSize = PassportSize.ALL.first(),
    val border: Boolean = true,
    val enlarge: Boolean = false,
    val card: CardDetails = CardDetails(),
    val cardDesign: CardDesign = CardDesign.BAND,
    val postcard: PostcardDesign = PostcardDesign.FULL,
    val title: String = "",
    val message: String = "",
    val month: YearMonth = YearMonth.now(),
    val monthCount: Int = 1,
    val weekStart: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek,
    val ruled: RuledKind = RuledKind.LINES,
    val code: CodeKind = CodeKind.QR,
    val layout: LabelLayout = LabelLayout.ALL.first(),
    val fillSheet: Boolean = true,
    val contacts: List<Contact>? = null,
) {
    /** True when there is enough to draw. */
    val complete: Boolean
        get() = when (maker) {
            Maker.PASSPORT, Maker.ID_CARD -> pictures.isNotEmpty()
            Maker.CARDS -> card.name.isNotBlank()
            Maker.LABELS -> entries.isNotEmpty() && badEntry == null
            Maker.BANNER -> title.isNotBlank()
            Maker.CONTACTS -> contacts.orEmpty().any { it.chosen }
            Maker.CALENDAR, Maker.POSTCARD, Maker.PAPER -> true
        }
    val entries: List<String> get() = message.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** The first label text that the chosen barcode cannot hold. */
    val badEntry: String? get() = if (code == CodeKind.NONE) null else entries.firstOrNull { !Stationery.canEncode(it, code) }
}

@HiltViewModel
class MakerViewModel @Inject constructor(saved: SavedStateHandle, @ApplicationContext private val context: Context, private val documents: DocumentStore, private val recents: RecentDao) : ViewModel() {
    private val maker = Maker.entries.firstOrNull { it.id == saved.get<String>("type") } ?: Maker.PASSPORT
    private val _state = MutableStateFlow(
        MakerState(maker, paper = if (maker == Maker.PASSPORT) Papers.PHOTO_4X6 else if (maker == Maker.POSTCARD) Papers.POSTCARD else UsualPaper.here(), copies = if (maker == Maker.CARDS) 10 else 8),
    )
    val state: StateFlow<MakerState> = _state.asStateFlow()

    fun change(edit: (MakerState) -> MakerState) = _state.update(edit)

    fun addPictures(uris: List<Uri>, replaceAt: Int? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val pixels = if (uris.size > 4) ImageTools.SCREEN_PIXELS * 2 else ImageTools.PRINT_PIXELS / 2
                val loaded = withContext(Dispatchers.IO) { uris.map { ImageTools.decode(context, it, pixels) } }
                _state.update { s ->
                    val list = when {
                        replaceAt != null && replaceAt < s.pictures.size -> s.pictures.mapIndexed { i, b -> if (i == replaceAt) loaded.first() else b }
                        maker == Maker.ID_CARD -> s.pictures + loaded
                        else -> loaded.take(1)
                    }
                    s.copy(busy = false, pictures = if (maker == Maker.ID_CARD) list.take(2) else list)
                }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    fun turn(index: Int) {
        val picture = _state.value.pictures.getOrNull(index) ?: return
        viewModelScope.launch {
            val turned = withContext(Dispatchers.Default) { ImageTools.apply(picture.copy(Bitmap.Config.ARGB_8888, false), ImageEdit(quarterTurns = 1)) }
            _state.update { s -> s.copy(pictures = s.pictures.mapIndexed { i, b -> if (i == index) turned else b }) }
        }
    }

    fun removePicture(index: Int) = _state.update { s -> s.copy(pictures = s.pictures.filterIndexed { i, _ -> i != index }) }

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
        Maker.PASSPORT -> Creations.passport(s.pictures.first(), s.passport, s.copies, s.paper, s.border)
        Maker.ID_CARD -> Creations.idCard(s.pictures.first(), s.pictures.getOrNull(1), s.paper, s.enlarge)
        Maker.CARDS -> Creations.businessCards(s.card, s.cardDesign, s.color, s.copies, s.paper)
        Maker.CALENDAR -> Stationery.calendar(List(s.monthCount) { s.month.plusMonths(it.toLong()) }, s.pictures.firstOrNull(), s.weekStart, s.color, s.paper, Locale.getDefault())
        Maker.LABELS -> Stationery.labels(s.entries, s.layout, s.code, s.fillSheet, Papers.A4)
        Maker.POSTCARD -> Creations.postcard(s.pictures.firstOrNull(), s.title, s.message, s.postcard, s.color, s.paper)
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
            try {
                val document = documents.create(title, DocumentKind.CREATED) { CanvasPdf.write(pages(s), it) }
                recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
                _state.update { it.copy(busy = false, ready = document.id) }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    fun shown() = _state.update { it.copy(ready = null, error = null) }

    private companion object {
        const val PREVIEW_PX = 1100f
    }
}
