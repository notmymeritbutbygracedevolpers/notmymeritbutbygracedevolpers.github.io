package app.printnest.hub.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.printnest.core.data.Doors
import app.printnest.core.design.NoticeText
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Digest
import app.printnest.core.hub.Money
import app.printnest.core.hub.Reminders
import app.printnest.core.hub.Renewals
import app.printnest.core.hub.Task
import app.printnest.core.policy.Day
import app.printnest.print.service.news.NoticeButton
import app.printnest.print.service.news.NoticeKind
import app.printnest.print.service.news.Notices
import app.printnest.print.service.news.OnWake
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Tells every morning what the day brings, tells about each policy in time, and rings for jobs at their minute. */
@Singleton
class HubReminders @Inject constructor(@ApplicationContext private val context: Context, private val store: HubStore, private val prefs: HubPrefs, private val notices: Notices) : OnWake {
    private val door = Mutex()
    private val following = AtomicBoolean()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override suspend fun wake() {
        look()
        follow()
    }

    /** A new job, or another time for the morning, changes when the phone has to wake up. */
    @OptIn(FlowPreview::class)
    private fun follow() {
        if (!following.compareAndSet(false, true)) return
        scope.launch { store.ready.map { it.tasks }.distinctUntilChanged().debounce(CALM_MS).collect { plan() } }
        scope.launch { prefs.settings.map { Triple(it.morning, it.morningMinute, it.steps) }.distinctUntilChanged().debounce(CALM_MS).collect { plan() } }
    }

    /** Tells what is due and has not been told yet, and sets the next alarm. */
    suspend fun look() = door.withLock {
        val state = store.open()
        val settings = prefs.now()
        val today = today()
        val minute = minuteNow()
        val told = prefs.told().filter { it.startsWith(today.iso) }.toMutableSet()
        fun first(what: String): Boolean = told.add("${today.iso} $what")
        if (settings.morning && minute >= settings.morningMinute && first("morning")) {
            val digest = Reminders.digest(state.contracts, state.tasks, state.clients, today, settings.steps)
            if (!digest.isEmpty) morning(digest)
            // Those that reach one of the chosen days get a notice with buttons of their own.
            Reminders.steps(state.contracts, today, settings.steps).take(MOST).forEach { renewal(it, today) }
        }
        for (task in Reminders.due(state.tasks, today)) if (task.minute in 0..minute && task.day == today && first("job ${task.id}")) job(task)
        prefs.setTold(told)
        plan(state.tasks, settings, today, minute)
    }

    private suspend fun plan() = plan(store.open().tasks, prefs.now(), today(), minuteNow())

    /** Wakes the phone for the morning notice or for the next job, whichever comes first. */
    private fun plan(tasks: List<Task>, settings: HubSettings, today: Day, minute: Int) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(context, RING, Intent(context, HubAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val times = ArrayList<Long>()
        if (settings.morning) times += at(if (minute < settings.morningMinute) today else today.plusDays(1), settings.morningMinute)
        Reminders.nextAlarm(tasks, today, minute)?.let { t -> t.day?.let { times += at(it, t.minute) } }
        val next = times.minOrNull() ?: return alarms.cancel(ring)
        // To the minute where the phone allows it, otherwise as soon as it wakes up.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring)
    }

    private fun at(day: Day, minute: Int): Long = Calendar.getInstance().apply { clear(); set(day.year, day.month - 1, day.day, minute / 60, minute % 60) }.timeInMillis

    private fun morning(digest: Digest) {
        val title = context.getString(if (digest.renewals.isNotEmpty()) R.string.hub_renewals_today else R.string.hub_today)
        val lines = (digest.renewals.map { "${it.name.ifBlank { it.about }} \u00b7 ${Renewals.words(it, digest.day)}" } + digest.tasks.map { it.title } + digest.birthdays.map { context.getString(R.string.hub_birthday, it.name) }).take(3)
        notices.show(NoticeKind.MORNING, "morning", NoticeText(title, lines, digest.line), Doors.pending(context, "hub"), listOf(NoticeButton(context.getString(R.string.hub_open_renewals), Doors.pending(context, "renewals")), NoticeButton(context.getString(R.string.hub_open_jobs), Doors.pending(context, "jobs"))))
    }

    private fun renewal(contract: Contract, today: Day) {
        val lines = listOf(listOf(contract.insurer, contract.about).filter { it.isNotBlank() }.distinct().joinToString(" \u00b7 "), if (contract.amount > 0) context.getString(R.string.hub_last_amount, Money.rupees(contract.amount)) else "")
        val buttons = listOf(NoticeButton(context.getString(R.string.hub_remind), Doors.pending(context, "remind/${contract.id}")), NoticeButton(context.getString(R.string.hub_look), Doors.pending(context, "policy/${contract.id}")))
        notices.show(NoticeKind.RENEWAL, contract.id, NoticeText(contract.name.ifBlank { contract.about }, lines, Renewals.words(contract, today)), Doors.pending(context, "policy/${contract.id}"), buttons)
    }

    private fun job(task: Task) = notices.show(
        NoticeKind.JOB, task.id, NoticeText(task.title, listOf(task.note), context.getString(R.string.hub_job_now)), Doors.pending(context, "jobs"),
        listOf(NoticeButton(context.getString(R.string.hub_open_jobs), Doors.pending(context, "jobs"))),
    )

    private companion object {
        const val RING = 7401
        const val CALM_MS = 800L

        /** More than a handful at once would only be wiped away. The others stand in the morning notice. */
        const val MOST = 5
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReminderDoor {
    fun reminders(): HubReminders
}

class HubAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = EntryPointAccessors.fromApplication(context, ReminderDoor::class.java).reminders()
        val open = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(MOST_MS) { reminders.look() }
            } finally {
                open.finish()
            }
        }
    }

    private companion object {
        const val MOST_MS = 8_000L
    }
}
