package app.printnest.render.cover

import android.util.LruCache
import app.printnest.core.model.PrintException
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
                PdfText.read(documents.pdf(id), MOST_PAGES)
            } catch (_: PrintException) {
                // A document without letters, such as a scan, is no policy that can be read.
                emptyList()
            }
            val policy = if (texts.isEmpty()) null else PolicyReader(texts, PinDirectory.kerala).read()?.takeIf { it.found >= LEAST }
            Known(texts, policy)
        }.also { held.put(id, it) }
    }

    /** What the policy says, or null when this is some other document. */
    suspend fun policy(id: String): Policy? = known(id).policy

    /** The letters of the first pages. */
    suspend fun text(id: String): String = known(id).texts.joinToString("\n") { it.text }

    /** A cover for the policy, with the seal and the places that the user has chosen. */
    suspend fun cover(policy: Policy): Cover = covers.open().let { CoverFiller.fill(it.fresh(), policy, it.amount) }

    private companion object {
        const val MOST_PAGES = 12
        const val LEAST = 3
    }
}
