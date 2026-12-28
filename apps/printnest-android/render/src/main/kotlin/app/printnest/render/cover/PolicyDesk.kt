package app.printnest.render.cover

import android.util.Log
import android.util.LruCache
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.Lesson
import app.printnest.core.policy.Lessons
import app.printnest.core.policy.PageText
import app.printnest.core.policy.PinDirectory
import app.printnest.core.policy.Policy
import app.printnest.core.policy.PolicyReader
import app.printnest.core.policy.Taught
import app.printnest.render.DocumentStore
import app.printnest.render.PdfText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Recognises insurance policies among the documents, and remembers what it has read while the app runs. */
@Singleton
class PolicyDesk @Inject constructor(private val documents: DocumentStore, private val covers: CoverStore, private val shelf: LessonShelf, private val news: PolicyNews) {
    private class Known(val texts: List<PageText>, val policy: Policy?)

    private val held = LruCache<String, Known>(12)
    private val door = Mutex()

    private suspend fun known(id: String): Known = door.withLock {
        held[id] ?: withContext(Dispatchers.IO) {
            val texts = words(documents.pdf(id))
            Known(texts, read(texts, shelf.all()))
        }.also { held.put(id, it) }
    }

    /** Printing waits for this answer, so a paper that does not sound like insurance is put aside after a few pages. */
    private fun words(pdf: File): List<PageText> = try {
        PdfText.read(pdf, MOST_PAGES) { read -> read.count { !it.isEmpty } >= FIRST_PAGES && !PolicyReader.likely(read) }
    } catch (_: PrintException) {
        // A document without letters, such as a scan, is no policy that can be read.
        emptyList()
    } catch (_: IOException) {
        // The same goes for one that is damaged. Whoever prints it hears about that.
        emptyList()
    }

    private fun read(texts: List<PageText>, lessons: List<Lesson>): Policy? = if (texts.isEmpty()) null else try {
        shielded({ IOException(it) }) { PolicyReader(texts, PinDirectory.kerala).read()?.let { Lessons.use(lessons, texts, it) }?.takeIf { it.found >= LEAST } }
    } catch (e: IOException) {
        Log.w("PrintNest", "This document could not be searched for a policy", e)
        null
    }

    /** Looks into a file that has just arrived on the phone, without taking it over. Null when it is no policy. */
    suspend fun glance(pdf: File): Policy? = shelf.all().let { lessons -> withContext(Dispatchers.IO) { read(words(pdf), lessons) } }

    /** The words of the first pages with their places. */
    suspend fun pages(id: String): List<PageText> = known(id).texts

    /**
     * The user has tapped the words [picked] on [page] and says what they are. The policy is put right at once, and the
     * next one from the same insurer is read like that by itself. Null when the words cannot be a [field].
     */
    suspend fun teach(id: String, page: Int, picked: Collection<Int>, field: Taught): Policy? {
        val texts = pages(id)
        val words = texts.getOrNull(page)?.lines.orEmpty()
        var at = 0
        val text = words.mapNotNull { line -> line.words.filterIndexed { i, _ -> at + i in picked }.joinToString(" ") { it.text }.ifEmpty { null }.also { at += line.words.size } }.joinToString("\n")
        if (!Lessons.good(field, text)) return null
        val before = policy(id) ?: Policy()
        val better = Lessons.put(before, field, text)
        Lessons.learn(texts, page, picked, field, before.insurer)?.let { shelf.add(it) }
        door.withLock { held.put(id, Known(texts, better)) }
        // The cover that waits for this policy takes the better value over. Everything else on it stays as it is.
        covers.drafts.value[id]?.let { draft -> covers.draft(id, retaught(draft, better, field)) }
        return better
    }

    private suspend fun retaught(draft: Cover, policy: Policy, field: Taught): Cover {
        val full = CoverFiller.fill(draft, policy, covers.open().amount)
        val parts = when (field) {
            Taught.NAME -> listOf(CoverField.NAME)
            Taught.ADDRESS -> listOf(CoverField.ADDRESS1, CoverField.ADDRESS2, CoverField.ADDRESS3, CoverField.REGION)
            Taught.AMOUNT -> listOf(CoverField.AMOUNT)
            Taught.EXPIRY -> listOf(CoverField.EXPIRY)
            Taught.VEHICLE -> listOf(CoverField.VEHICLE)
            Taught.MOBILE -> listOf(CoverField.MOBILE)
            Taught.NUMBER -> emptyList()
        }
        return parts.fold(draft) { cover, part -> cover.with(part, full.text(part)) }
    }

    /** The policy of a document with everything that was put right on its cover. */
    suspend fun corrected(id: String): Policy? = policy(id)?.let { CoverFiller.corrected(it, covers.drafts.value[id]) }

    /** Something was done with a policy. Whoever keeps books about it hears of it. */
    suspend fun tell(step: PolicyStep, id: String) {
        corrected(id)?.let { news.tell(step, it, id) }
    }

    /** What the policy says, or null when this is some other document. */
    suspend fun policy(id: String): Policy? = known(id).policy

    /** The letters of the first pages. */
    suspend fun text(id: String): String = known(id).texts.joinToString("\n") { it.text }

    /** The cover for the policy in document [id]: the one that somebody is working on, or a new one with the seal, the places and the numbers that the phone remembers. */
    suspend fun cover(policy: Policy, id: String): Cover = covers.drafts.value[id] ?: covers.open().let { desk ->
        CoverFiller.remembered(CoverFiller.fill(desk.fresh(), policy, desk.amount), policy, desk.kept.map { it.cover })
    }.also { covers.draft(id, it) }

    private companion object {
        const val MOST_PAGES = 12
        const val FIRST_PAGES = 3
        const val LEAST = 3
    }
}
