package app.printnest.render.cover

import android.util.Log
import android.util.LruCache
import app.printnest.core.model.PrintException
import app.printnest.core.model.shielded
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.PageText
import app.printnest.core.policy.PinDirectory
import app.printnest.core.policy.Policy
import app.printnest.core.policy.PolicyReader
import app.printnest.render.DocumentStore
import app.printnest.render.PdfText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Recognises insurance policies among the documents, and remembers what it has read while the app runs. */
@Singleton
class PolicyDesk @Inject constructor(private val documents: DocumentStore, private val covers: CoverStore) {
    private class Known(val texts: List<PageText>, val policy: Policy?)

    private val held = LruCache<String, Known>(12)
    private val door = Mutex()

    private suspend fun known(id: String): Known = door.withLock {
        held[id] ?: withContext(Dispatchers.IO) {
            val texts = try {
                // Printing waits for this answer, so a paper that does not sound like insurance is put aside after a few pages.
                PdfText.read(documents.pdf(id), MOST_PAGES) { read -> read.count { !it.isEmpty } >= FIRST_PAGES && !PolicyReader.likely(read) }
            } catch (_: PrintException) {
                // A document without letters, such as a scan, is no policy that can be read.
                emptyList()
            }
            Known(texts, if (texts.isEmpty()) null else read(texts))
        }.also { held.put(id, it) }
    }

    private fun read(texts: List<PageText>): Policy? = try {
        shielded({ IOException(it) }) { PolicyReader(texts, PinDirectory.kerala).read()?.takeIf { it.found >= LEAST } }
    } catch (e: IOException) {
        Log.w("PrintNest", "This document could not be searched for a policy", e)
        null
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
