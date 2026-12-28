package app.printnest.feature.design

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.camera.Brought
import app.printnest.core.data.SettingsRepository
import app.printnest.core.design.CalendarPlan
import app.printnest.core.design.CalendarStyle
import app.printnest.core.design.Calendars
import app.printnest.core.design.Design
import app.printnest.core.design.PassSize
import app.printnest.core.design.Passports
import app.printnest.core.design.Post
import app.printnest.core.design.PostStyle
import app.printnest.core.design.Sheet
import app.printnest.core.design.Sheets
import app.printnest.core.model.PrintError
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.troubleOf
import app.printnest.render.ImageTools
import app.printnest.render.design.DesignStore
import app.printnest.render.design.SavedDesign
import app.printnest.render.share.PictureSupply
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The kinds of things that can be made from a template. */
enum class Kind(val id: String) { MEMORIAL("memorial"), CALENDAR("calendar"), POST("post"), CARDS("idcard"), PASSPORT("passport"), MINE("mine") }

data class GalleryState(
    val kind: Kind, val sheet: Sheet = Sheets.A4, val turned: Boolean = false, val plan: CalendarPlan = CalendarPlan(nextYear()), val holidays: Boolean = true, val from: String = "", val to: List<String> = emptyList(), val draft: String = "", val postStyle: PostStyle = PostStyle.CLASSIC,
    val columns: Int = 0, val pass: PassSize = Passports.SIZES[0], val count: Int = 0, val border: Boolean = false, val caption: String = "", val saved: List<SavedDesign> = emptyList(), val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null,
) {
    val paper: Sheet get() = if (turned) sheet.turned else sheet

    /** How many passport photos: the number that was chosen, or else as many as fit on one paper. */
    val number: Int get() = if (count > 0) count else Passports.room(pass, sheet)

    /** Everybody who gets a letter. An address that was typed but not added yet counts too. */
    val everybody: List<String> get() = if (draft.isBlank()) to else to + draft.trim()

    companion object {
        /** From autumn on most people want the calendar of the coming year. */
        fun nextYear(): Int = Calendar.getInstance().let { it.get(Calendar.YEAR) + if (it.get(Calendar.MONTH) >= Calendar.SEPTEMBER) 1 else 0 }
    }
}

@HiltViewModel
class GalleryViewModel @Inject constructor(saved: SavedStateHandle, private val store: DesignStore, private val prefs: SettingsRepository, @param:ApplicationContext private val context: Context, val supplies: Set<@JvmSuppressWildcards PictureSupply>) : ViewModel(Mishaps.scope()) {
    private val kind = Kind.entries.firstOrNull { it.id == saved.get<String>("kind") } ?: Kind.MINE
    private val _state = MutableStateFlow(
        GalleryState(kind, sheet = when (kind) { Kind.MEMORIAL -> Sheets.CARD_4X6; Kind.POST -> Sheets.NO10; Kind.PASSPORT -> Sheets.CARD_4X6; else -> Sheets.A4 }, turned = kind == Kind.POST),
    )
    val state: StateFlow<GalleryState> = _state.asStateFlow()
    private val samples = LruCache<String, Bitmap>(120)

    /** The frames and backgrounds that several templates share are read only once. */
    private val shelf = store.shelf(SAMPLE, 24 * 1024)

    init {
        viewModelScope.launch { _state.update { it.copy(from = prefs.senderAddress.first()) } }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { _state.update { it.copy(saved = store.list()) } }
    }

    fun change(edit: (GalleryState) -> GalleryState) = _state.update(edit)
    fun shown() = _state.update { it.copy(ready = null, error = null) }

    /** A small picture of a template on the chosen paper. */
    suspend fun sample(key: String, make: () -> Design): Bitmap? {
        samples[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            try {
                store.picture(SAMPLE, make(), 0, SAMPLE_WIDTH, empties = true, shelf = shelf).also { samples.put(key, it) }
            } catch (_: OutOfMemoryError) {
                // The template can be opened without its small picture.
                null
            }
        }
    }

    suspend fun picture(design: SavedDesign): Bitmap? = withContext(Dispatchers.Default) {
        val whole = store.load(design.id) ?: return@withContext null
        try {
            store.picture(design.id, whole, 0, SAMPLE_WIDTH, empties = true)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    // ---- Making something new ----

    fun calendar(style: CalendarStyle): Design = _state.value.let { s -> Calendars.make(style, s.plan.copy(notes = if (s.holidays) Calendars.usualDays(s.plan.year) + (if (s.plan.firstMonth + s.plan.months > 13) Calendars.usualDays(s.plan.year + 1) else emptyList()) else emptyList()), s.paper) }

    fun post(): Design = _state.value.let { s -> if (s.columns > 0) Post.labels(s.everybody, s.columns, s.columns * 4, Sheets.A4) else Post.make(s.from, s.everybody, s.postStyle, s.paper) }

    fun passport(photo: String = ""): Design = _state.value.let { s -> Passports.make(s.pass, s.sheet, s.number, border = if (s.border) 0.25f else 0f, caption = s.caption, photo = photo) }

    /** Saves a new design, puts [photos] into its empty places one after the other, and opens it. */
    fun create(design: Design, photos: List<Uri> = emptyList()) = work {
        val id = store.newId()
        val names = photos.map { store.addPhoto(id, it) }
        store.save(id, design.filled(names))
        if (design.template.startsWith("post") || design.template == "labels" || _state.value.kind == Kind.POST) prefs.setSender(_state.value.from)
        _state.update { it.copy(ready = id) }
    }

    /** What the user has brought, as one picture that can be cut. */
    suspend fun picture(brought: Brought): Bitmap? = Mishaps.guard {
        withContext(Dispatchers.IO) { brought.picture ?: brought.files.firstOrNull()?.let { ImageTools.decode(it, ImageTools.PRINT_PIXELS / 2) } ?: brought.uris.firstOrNull()?.let { ImageTools.decode(context, it, ImageTools.PRINT_PIXELS / 2) } }
    }

    /** The passport sheet with a photo that has just been cut. */
    fun createPassport(picture: Bitmap) = work {
        val id = store.newId()
        store.save(id, passport(store.addPhoto(id, picture)))
        _state.update { it.copy(ready = id) }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            store.delete(id)
            refresh()
        }
    }

    fun copy(id: String) {
        viewModelScope.launch {
            store.duplicate(id)
            refresh()
        }
    }

    /** One thing at a time, so that a quick second tap does not make a second design. */
    private fun work(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val error = troubleOf(block)
            _state.update { it.copy(busy = false, error = error ?: it.error) }
        }
    }

    private companion object {
        const val SAMPLE = "sample"
        const val SAMPLE_WIDTH = 340
    }
}

private fun nextYear() = GalleryState.nextYear()
