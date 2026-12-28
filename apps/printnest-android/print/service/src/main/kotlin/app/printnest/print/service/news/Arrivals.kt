package app.printnest.print.service.news

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import app.printnest.core.data.Doors
import app.printnest.core.data.RecentDao
import app.printnest.core.data.RecentEntity
import app.printnest.core.data.SettingsRepository
import app.printnest.core.design.NoticeText
import app.printnest.core.policy.Policy
import app.printnest.print.service.R
import app.printnest.render.DocumentImporter
import app.printnest.render.FileKind
import app.printnest.render.FoundFile
import app.printnest.render.ImportResult
import app.printnest.render.PhoneFiles
import app.printnest.render.PreparedDocument
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.cover.PolicyStep
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Finds policies that have been downloaded or sent to this phone, and tells that they are ready to be printed and sent on. */
@Singleton
class Arrivals @Inject constructor(
    @ApplicationContext private val context: Context, private val files: PhoneFiles, private val importer: DocumentImporter, private val policies: PolicyDesk, private val recents: RecentDao, private val prefs: SettingsRepository, private val notices: Notices,
) {
    private val door = Mutex()

    /** The insurance hub does the same and more, so only one of the two apps tells about a policy. */
    private val otherTells: Boolean
        get() = !context.packageName.endsWith(HUB) && try {
            context.packageManager.getPackageInfo(context.packageName + HUB, 0) != null
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    suspend fun wanted(): Boolean = files.allowed && prefs.arrivals.first() && !otherTells

    /** Looks at the PDFs that have come since the last time. True when one of them is still being written, and somebody should look again in a moment. */
    suspend fun look(): Boolean = door.withLock {
        if (!wanted()) return false
        val now = System.currentTimeMillis()
        val since = prefs.lookedAt()
        // The first time there is nothing new. All the policies of the last years are none of it.
        if (since == 0L) {
            prefs.setLookedAt(now)
            return false
        }
        val fresh = files.newest(MOST).filter { it.kind == FileKind.PDF && it.modified > since }.sortedBy { it.modified }
        val (written, busy) = fresh.partition { it.modified < now - SETTLE_MS }
        written.takeLast(AT_ONCE).forEach { take(it) }
        written.lastOrNull()?.let { prefs.setLookedAt(it.modified) }
        busy.isNotEmpty()
    }

    private suspend fun take(file: FoundFile) {
        val source = File(file.uri.path ?: return)
        val copy = File(context.cacheDir, "arrivals/${UUID.randomUUID()}.pdf")
        val policy = try {
            withContext(Dispatchers.IO) {
                copy.parentFile?.mkdirs()
                source.copyTo(copy)
            }
            policies.glance(copy)
        } catch (_: IOException) {
            // It was moved or deleted a moment ago.
            null
        } finally {
            copy.delete()
        } ?: return
        val result = importer.import(listOf(file.uri))
        if (result is ImportResult.Ready) tell(result.document, policy)
    }

    /** A policy that was downloaded inside the app is known already. */
    suspend fun tell(document: PreparedDocument, policy: Policy) {
        recents.save(RecentEntity(document.id, document.title, document.kind.name, document.pageCount, System.currentTimeMillis()))
        policies.tell(PolicyStep.ARRIVED, document.id)
        val text = NoticeText(
            policy.name.ifBlank { document.title }, listOf(context.getString(R.string.notice_policy_ready), listOf(policy.vehicle.ifEmpty { policy.type }, if (policy.amount.isBlank()) "" else "\u20b9${policy.amount}").filter { it.isNotBlank() }.joinToString(" \u00b7 "), policy.insurer),
            policy.expiry?.let { context.getString(R.string.notice_policy_ends, it.toString()) }.orEmpty(),
        )
        notices.show(
            NoticeKind.POLICY, document.id, text, Doors.pending(context, "preview/${document.id}"),
            listOf(NoticeButton(context.getString(R.string.notice_print), Doors.pending(context, "preview/${document.id}")), NoticeButton(context.getString(R.string.notice_send), Doors.pending(context, "send/${document.id}")), NoticeButton(context.getString(R.string.notice_cover), Doors.pending(context, "cover/${document.id}"))),
        )
    }

    companion object {
        /** The ending of the package name that tells the hub from PrintNest. */
        const val HUB = ".hub"
        private const val MOST = 60
        private const val AT_ONCE = 6
        private const val SETTLE_MS = 1_500L
    }
}
