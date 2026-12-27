package app.printnest.render.cover

import android.content.Context
import app.printnest.core.design.Bag
import app.printnest.core.design.Json
import app.printnest.core.policy.AgentSeal
import app.printnest.core.policy.AmountStyle
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverAlign
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverNote
import app.printnest.core.policy.CoverStyle
import app.printnest.render.CanvasPdf
import app.printnest.render.DocumentKind
import app.printnest.render.DocumentStore
import app.printnest.render.PreparedDocument
import app.printnest.render.design.DesignStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A finished cover in the list of the last ones. */
data class KeptCover(val id: String, val cover: Cover, val made: Long, val document: String = "")

/** Everything that the cover studio keeps on this phone. [seals] are typed once and then used again and again. */
data class CoverDesk(
    val current: Cover = Cover.EMPTY, val seals: List<AgentSeal> = emptyList(), val seal: String = "", val amount: AmountStyle = AmountStyle.POINT, val styles: Map<CoverField, CoverStyle> = Cover.STYLES, val kept: List<KeptCover> = emptyList(),
) {
    val chosen: AgentSeal? get() = seals.firstOrNull { it.id == seal } ?: seals.firstOrNull()

    /** An empty cover with the seal and with the places that the user has set. */
    fun fresh(): Cover = Cover(mapOf(CoverField.TO to "To"), styles).with(chosen)
}

@Singleton
class CoverStore @Inject constructor(@ApplicationContext private val context: Context, private val documents: DocumentStore, designs: DesignStore) {
    val painter = CoverPainter(designs.typefaces)
    private val file = File(context.filesDir, "covers.json")
    private val door = Mutex()
    private val _desk = MutableStateFlow<CoverDesk?>(null)

    /** Null until the file has been read. */
    val desk: StateFlow<CoverDesk?> = _desk.asStateFlow()
    private val _drafts = MutableStateFlow<Map<String, Cover>>(emptyMap())

    /** The covers that are being worked on, by the document that they belong to. The studio, the preview and the printing all use the same one. */
    val drafts: StateFlow<Map<String, Cover>> = _drafts.asStateFlow()

    fun draft(document: String, cover: Cover) {
        if (document.isNotEmpty()) _drafts.update { it + (document to cover) }
    }

    suspend fun open(): CoverDesk = door.withLock {
        _desk.value ?: withContext(Dispatchers.IO) { read() }.also { _desk.value = it }
    }

    suspend fun change(edit: (CoverDesk) -> CoverDesk) {
        open()
        door.withLock {
            val next = edit(_desk.value ?: CoverDesk())
            _desk.value = next
            withContext(Dispatchers.IO) { write(next) }
        }
    }

    /** Puts a finished cover into the list. The same customer and vehicle take their old place again. */
    suspend fun keep(cover: Cover, document: String = "") = change { desk ->
        val same = desk.kept.firstOrNull { it.cover.text(CoverField.VEHICLE) == cover.text(CoverField.VEHICLE) && it.cover.text(CoverField.NAME) == cover.text(CoverField.NAME) }
        val entry = KeptCover(same?.id ?: UUID.randomUUID().toString(), cover, System.currentTimeMillis(), document.ifEmpty { same?.document.orEmpty() })
        desk.copy(kept = (listOf(entry) + desk.kept.filter { it.id != same?.id }).take(MOST))
    }

    /** One page for each cover, in the real size. */
    suspend fun document(covers: List<Cover>): PreparedDocument =
        documents.create(if (covers.size == 1) covers[0].fileName else "Policy covers", DocumentKind.CREATED) { out -> CanvasPdf.write(covers.map { painter.page(it) }, out) }

    // ---- The file ----

    private fun read(): CoverDesk {
        val bag = try {
            if (file.exists()) Bag.of(file.readText()) else null
        } catch (_: IOException) {
            // Without the file the studio starts empty.
            null
        } ?: return CoverDesk()
        val styles = Cover.STYLES + styles(bag.inner("styles"))
        return CoverDesk(
            bag.inner("current")?.let(::cover) ?: Cover.EMPTY, bag.bags("seals").map { AgentSeal(it.text("id"), it.text("title"), it.text("details")) }, bag.text("seal"), bag.choice("amount", AmountStyle.POINT), styles,
            bag.bags("kept").mapNotNull { b -> b.inner("cover")?.let { KeptCover(b.text("id"), cover(it), b.long("made"), b.text("document")) } },
        )
    }

    private fun write(d: CoverDesk) {
        val text = Json.write(
            mapOf(
                "current" to map(d.current), "seals" to d.seals.map { mapOf("id" to it.id, "title" to it.title, "details" to it.details) }, "seal" to d.seal, "amount" to d.amount.name, "styles" to map(d.styles),
                "kept" to d.kept.map { mapOf("id" to it.id, "cover" to map(it.cover), "made" to it.made, "document" to it.document) },
            ),
        )
        val fresh = File(file.path + ".new")
        try {
            fresh.writeText(text)
            fresh.renameTo(file)
        } catch (_: IOException) {
            // The phone is full. What is on the screen stays, and the next change tries again.
            fresh.delete()
        }
    }

    private fun map(c: Cover): Map<String, Any?> = mapOf("texts" to c.texts.mapKeys { it.key.key }, "styles" to map(c.styles), "notes" to c.notes.map { mapOf("id" to it.id, "text" to it.text, "style" to map(it.style)) })
    private fun map(s: Map<CoverField, CoverStyle>): Map<String, Any?> = s.map { (k, v) -> k.key to map(v) }.toMap()
    private fun map(s: CoverStyle): Map<String, Any?> = mapOf("left" to s.left, "top" to s.top, "size" to s.size, "bold" to s.bold, "angle" to s.angle, "color" to s.color, "border" to s.border, "align" to s.align.name, "line" to s.lineHeight)

    private fun cover(b: Bag): Cover {
        val texts = b.inner("texts")
        return Cover(
            CoverField.entries.mapNotNull { f -> texts?.text(f.key)?.takeIf { it.isNotEmpty() }?.let { f to it } }.toMap(), Cover.STYLES + styles(b.inner("styles")),
            b.bags("notes").mapNotNull { n -> n.inner("style")?.let { CoverNote(n.text("id"), n.text("text"), style(it)) } },
        )
    }

    private fun styles(b: Bag?): Map<CoverField, CoverStyle> = CoverField.entries.mapNotNull { f -> b?.inner(f.key)?.let { f to style(it) } }.toMap()
    private fun style(b: Bag) = CoverStyle(b.num("left", 50f), b.num("top", 50f), b.num("size", 16f), b.flag("bold"), b.num("angle"), b.int("color", CoverStyle.GREEN), b.flag("border"), b.choice("align", CoverAlign.CENTER), b.num("line", 1.4f))

    private companion object {
        const val MOST = 120
    }
}
