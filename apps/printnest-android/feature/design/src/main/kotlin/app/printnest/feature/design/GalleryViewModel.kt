package app.printnest.feature.design

import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.SettingsRepository
import app.printnest.core.design.CalendarPlan
import app.printnest.core.design.CalendarStyle
import app.printnest.core.design.Calendars
import app.printnest.core.design.Design
import app.printnest.core.design.PassSize
import app.printnest.core.design.Passports
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.Post
import app.printnest.core.design.PostStyle
import app.printnest.core.design.Sheet
import app.printnest.core.design.Sheets
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.explained
import app.printnest.render.design.DesignStore
import app.printnest.render.design.SavedDesign
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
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
    val columns: Int = 0, val pass: PassSize = Passports.SIZES[0], val count: Int = 8, val border: Boolean = false, val caption: String = "", val saved: List<SavedDesign> = emptyList(), val busy: Boolean = false, val error: PrintError? = null, val ready: String? = null,
) {
    val paper: Sheet get() = if (turned) sheet.turned else sheet

    /** Everybody who gets a letter. An address that was typed but not added yet counts too. */
    val everybody: List<String> get() = if (draft.isBlank()) to else to + draft.trim()

    companion object {
        /** From autumn on most people want the calendar of the coming year. */
        fun nextYear(): Int = Calendar.getInstance().let { it.get(Calendar.YEAR) + if (it.get(Calendar.MONTH) >= Calendar.SEPTEMBER) 1 else 0 }
    }
}

@HiltViewModel
class GalleryViewModel @Inject constructor(saved: SavedStateHandle, private val store: DesignStore, private val prefs: SettingsRepository) : ViewModel(Mishaps.scope()) {
    private val kind = Kind.entries.firstOrNull { it.id == saved.get<String>("kind") } ?: Kind.MINE
    private val _state = MutableStateFlow(
        GalleryState(kind, sheet = when (kind) { Kind.MEMORIAL -> Sheets.CARD_4X6; Kind.POST -> Sheets.NO10; Kind.PASSPORT -> Sheets.CARD_4X6; else -> Sheets.A4 }, turned = kind == Kind.POST),
    )
    val state: StateFlow<GalleryState> = _state.asStateFlow()
    private val samples = LruCache<String, Bitmap>(80)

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
                store.picture(SAMPLE, make(), 0, SAMPLE_WIDTH, empties = true).also { samples.put(key, it) }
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

    fun passport(photo: String = ""): Design = _state.value.let { s -> Passports.make(s.pass, s.sheet, s.count, border = if (s.border) 0.25f else 0f, caption = s.caption, photo = photo) }

    /** Saves a new design, puts [photos] into its empty places one after the other, and opens it. */
    fun create(design: Design, photos: List<Uri> = emptyList()) = work {
        val id = store.newId()
        val names = photos.map { store.addPhoto(id, it) }
        store.save(id, design.filled(names))
        if (design.template.startsWith("post") || design.template == "labels" || _state.value.kind == Kind.POST) prefs.setSender(_state.value.from)
        _state.update { it.copy(ready = id) }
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

    private fun work(block: suspend () -> Unit) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                explained { block() }
                _state.update { it.copy(busy = false) }
            } catch (e: PrintException) {
                _state.update { it.copy(busy = false, error = e.error) }
            } catch (e: IOException) {
                _state.update { it.copy(busy = false, error = e.asFileError()) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(busy = false, error = PrintError.NotEnoughMemory) }
            }
        }
    }

    private companion object {
        const val SAMPLE = "sample"
        const val SAMPLE_WIDTH = 340
    }
}

private fun nextYear() = GalleryState.nextYear()

/** Puts photos into the places that are still empty, page by page. Places with the same name get the same photo when the copies are in step. */
internal fun Design.filled(photos: List<String>): Design {
    if (photos.isEmpty()) return this
    var next = 0
    val byRole = HashMap<String, String>()
    val same = inStep
    return copy(
        pages = pages.map { p ->
            p.copy(
                items = p.items.map { item ->
                    if (item !is PhotoItem || item.photo.isNotEmpty()) item else {
                        val name = if (same) byRole.getOrPut(item.role) { photos.getOrNull(next++).orEmpty() } else photos.getOrNull(next++).orEmpty()
                        if (name.isEmpty()) item else item.copy(photo = name)
                    }
                },
            )
        },
    )
}

