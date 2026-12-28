package app.printnest.print.service.news

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** Android starts this for a moment when files have come or gone. The app does not have to stay awake for it. */
@AndroidEntryPoint
class ArrivalJob : JobService() {
    @Inject lateinit var arrivals: Arrivals

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            try {
                var tries = 0
                while (arrivals.look() && tries++ < MOST_TRIES) delay(AGAIN_MS)
            } catch (e: IOException) {
                Log.w("PrintNest", "The new files could not be looked at", e)
            } catch (e: IllegalStateException) {
                Log.w("PrintNest", "The new files could not be looked at", e)
            }
            // Waiting for the next change ends this job. That way nothing is missed in between.
            if (arrivals.wanted()) follow(this@ArrivalJob) else jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val unfinished = work?.isActive == true
        work?.cancel()
        return unfinished
    }

    companion object {
        private const val ID = 7101
        private const val MOST_TRIES = 6
        private const val AGAIN_MS = 2_500L

        /** Asks Android to say when files come or go. This works once, so it is asked again every time. */
        fun follow(context: Context) {
            val files = JobInfo.TriggerContentUri(MediaStore.Files.getContentUri("external"), JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS)
            val job = JobInfo.Builder(ID, ComponentName(context, ArrivalJob::class.java)).addTriggerContentUri(files).setTriggerContentUpdateDelay(1_000).setTriggerContentMaxDelay(6_000).build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun rest(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(ID)
    }
}

/** Begins to follow new files, or stops when the user does not want that any more. */
class ArrivalWatch @Inject constructor(@ApplicationContext private val context: Context, private val arrivals: Arrivals) : OnWake {
    override suspend fun wake() {
        if (!arrivals.wanted()) return ArrivalJob.rest(context)
        arrivals.look()
        ArrivalJob.follow(context)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ArrivalModule {
    @Binds @IntoSet abstract fun watch(watch: ArrivalWatch): OnWake
}
