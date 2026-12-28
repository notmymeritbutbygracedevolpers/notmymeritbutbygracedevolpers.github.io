package app.printnest.feature.campus

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import app.printnest.core.data.Doors
import app.printnest.core.data.SettingsRepository
import app.printnest.core.design.NoticeText
import app.printnest.core.hub.CampusJob
import app.printnest.core.hub.CampusTrouble
import app.printnest.print.service.news.NoticeButton
import app.printnest.print.service.news.NoticeKind
import app.printnest.print.service.news.Notices
import app.printnest.print.service.news.OnWake
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Tells when somebody has sent something to the print desk, also while the app is closed. */
class CampusWatch @Inject constructor(@ApplicationContext private val context: Context, private val desk: CampusDesk, private val prefs: SettingsRepository, private val notices: Notices) : OnWake {
    override suspend fun wake() {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (!prefs.campus.first().watch || !desk.signedIn()) return scheduler.cancel(ID)
        if (scheduler.getPendingJob(ID) != null) return
        scheduler.schedule(JobInfo.Builder(ID, ComponentName(context, CampusClock::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(EVERY_MS).build())
    }

    /** Looks for orders that have come since the last look. */
    suspend fun look() {
        val state = prefs.campus.first()
        if (!state.watch) return
        val waiting = desk.jobs().filter { it.waiting && !it.walkIn && it.created > state.seen }
        if (waiting.isEmpty()) return
        prefs.setCampus(prefs.campus.first().copy(seen = waiting.maxOf { it.created }))
        val lines = waiting.take(3).map { words(it) }
        val title = if (waiting.size == 1) context.getString(R.string.campus_new_one) else context.getString(R.string.campus_new_many, waiting.size)
        notices.show(NoticeKind.CAMPUS, "orders", NoticeText(title, lines, context.getString(R.string.campus_desk)), Doors.pending(context, "campus"), listOf(NoticeButton(context.getString(R.string.campus_open), Doors.pending(context, "campus"))))
    }

    private fun words(j: CampusJob): String {
        val token = context.getString(R.string.campus_token, j.token.ifBlank { j.code })
        val color = context.getString(if (j.color) R.string.campus_in_colour else R.string.campus_in_mono)
        return if (j.files.size == 1) context.getString(R.string.campus_one_file, token, color) else context.getString(R.string.campus_files, token, j.files.size, color)
    }

    companion object {
        private const val ID = 7201

        /** Android does not wake an app more often than this. */
        private const val EVERY_MS = 15 * 60 * 1000L
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CampusModule {
    @Binds @IntoSet abstract fun watch(watch: CampusWatch): OnWake
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CampusDoor {
    fun watch(): CampusWatch
}

class CampusClock : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val watch = EntryPointAccessors.fromApplication(this, CampusDoor::class.java).watch()
        work = scope.launch {
            try {
                watch.look()
            } catch (e: IOException) {
                // Without the internet there is nothing to tell. The next look comes in a quarter of an hour.
                Log.i("PrintNest", "The print desk did not answer", e)
            } catch (e: CampusTrouble) {
                Log.i("PrintNest", "The print desk refused", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false
    }
}
