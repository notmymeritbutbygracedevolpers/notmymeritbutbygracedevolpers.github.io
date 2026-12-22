package app.printnest.print.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.printnest.core.data.JobRepository
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintJob
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Keeps the app alive while jobs run, and shows their progress with a Cancel button. */
@AndroidEntryPoint
class PrintJobService : Service() {
    @Inject lateinit var jobs: JobRepository

    @Inject lateinit var manager: PrintJobManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching = false

    /** The number that Android gave to the latest start of this service. */
    private val starts = MutableStateFlow(0)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        show(null, 0)
        if (intent?.action == ACTION_CANCEL) manager.cancel(intent.getLongExtra(EXTRA_JOB, -1))
        starts.value = startId
        if (!watching) {
            watching = true
            scope.launch { combine(jobs.jobs, starts, ::Pair).collectLatest { (list, start) -> look(list, start) } }
        }
        return START_NOT_STICKY
    }

    private suspend fun look(list: List<PrintJob>, start: Int) {
        // A start can overtake the news about its own job. Before the service goes, the queue is asked once more.
        val active = list.filter { !it.state.finished }.ifEmpty { jobs.unfinished() }
        if (active.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            // Only ends the start that it names. Without the number, a job that comes in at this very moment would find the
            // service gone, and Android ends the whole app for that.
            stopSelf(start)
        } else {
            show(active.lastOrNull { it.state != JobState.QUEUED } ?: active.last(), active.size)
        }
    }

    private fun show(job: PrintJob?, count: Int) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, build(job, count), type)
    }

    private fun build(job: PrintJob?, count: Int): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.channel_printing), NotificationManager.IMPORTANCE_LOW))
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val builder = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification).setOngoing(true).setContentIntent(open).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (job == null) return builder.setContentTitle(getString(R.string.notification_starting)).setProgress(0, 0, true).build()
        val more = if (count > 1) getString(R.string.notification_more, count - 1) else ""
        builder.setContentTitle(job.title).setContentText("${job.state.label} - ${job.printerName}$more")
        val attention = job.state == JobState.NEEDS_ATTENTION
        if (attention) builder.setContentText(job.errorTitle) else builder.setProgress(100, (job.progress * 100).toInt(), job.sheetsTotal == 0)
        val cancel = Intent(this, PrintJobService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_JOB, job.id)
        builder.addAction(0, getString(R.string.action_cancel), PendingIntent.getService(this, job.id.toInt(), cancel, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return builder.build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "printing"
        private const val NOTIFICATION_ID = 41
        private const val ACTION_CANCEL = "app.printnest.CANCEL"
        private const val EXTRA_JOB = "job"

        fun intent(context: Context): Intent = Intent(context, PrintJobService::class.java)
    }
}
