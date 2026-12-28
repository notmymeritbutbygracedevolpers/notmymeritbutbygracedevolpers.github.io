package app.printnest.feature.hub

import android.app.PendingIntent
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.SizeF
import android.widget.RemoteViews
import app.printnest.core.design.Guide
import app.printnest.core.hub.Ages
import app.printnest.core.hub.BookKind
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Due
import app.printnest.core.hub.Ledgers
import app.printnest.core.hub.Money
import app.printnest.core.hub.Months
import app.printnest.core.hub.Portal
import app.printnest.core.hub.Portals
import app.printnest.core.hub.Reminders
import app.printnest.core.hub.Renewals
import app.printnest.core.hub.Task
import app.printnest.core.policy.Day
import app.printnest.feature.widgets.Board
import app.printnest.feature.widgets.BoardProvider
import app.printnest.feature.widgets.Tile
import app.printnest.feature.widgets.WidgetButton
import app.printnest.feature.widgets.WidgetKit
import app.printnest.feature.widgets.WidgetTool
import app.printnest.hub.data.HubPrefs
import app.printnest.hub.data.HubState
import app.printnest.hub.data.HubStore
import app.printnest.hub.data.today
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import app.printnest.core.ui.R as Ui

@Module
@InstallIn(SingletonComponent::class)
abstract class HubBoardModule {
    @Binds @IntoSet abstract fun today(board: TodayBoard): Board
    @Binds @IntoSet abstract fun renewals(board: RenewalsBoard): Board
    @Binds @IntoSet abstract fun next(board: NextBoard): Board
    @Binds @IntoSet abstract fun jobs(board: JobsBoard): Board
    @Binds @IntoSet abstract fun ledger(board: LedgerBoard): Board
    @Binds @IntoSet abstract fun portals(board: PortalsBoard): Board
}

class TodayWidget : BoardProvider()
class RenewalsWidget : BoardProvider()
class NextWidget : BoardProvider()
class JobsWidget : BoardProvider()
class LedgerWidget : BoardProvider()
class PortalsWidget : BoardProvider()

/** The open policies, the nearest end first. Those that ended long ago stand at the end. */
private fun HubState.coming(today: Day): List<Contract> = Renewals.open(contracts, today).filter { Renewals.left(it, today) != null }.sortedBy { c -> (Renewals.left(c, today) ?: 0).let { if (it < 0) LATER - it else it } }

private fun tile(contract: Contract, today: Day): Tile = when (Renewals.due(contract, today)) { Due.LATE, Due.TODAY -> Tile.LATE; Due.WEEK -> Tile.YELLOW; else -> Tile.CYAN }

private fun about(c: Contract): String = listOf(c.about, c.insurer, if (c.amount > 0) Money.rupees(c.amount) else "").filter { it.isNotBlank() }.distinct().joinToString(" \u00b7 ")

private const val LATER = 100_000

/** The day in four numbers, and below it the tools that an agent needs first. */
class TodayBoard @Inject constructor(private val store: HubStore, private val prefs: HubPrefs) : Board {
    override val provider: Class<out AppWidgetProvider> = TodayWidget::class.java
    override val title = R.string.board_today
    override val about = R.string.board_today_about
    override val guide = Guide.RENEW
    override val sizes = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(250f, 190f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val now = today()
        val name = prefs.now().name
        val groups = Renewals.groups(state.contracts, now)
        fun count(vararg due: Due) = due.sumOf { groups[it].orEmpty().size }
        return { size ->
            with(kit) {
                val numbers = listOf(
                    number("${count(Due.LATE)}", words(R.string.board_ended), if (count(Due.LATE) > 0) Tile.PINK else Tile.CYAN, "renewals"), number("${count(Due.TODAY, Due.WEEK)}", words(R.string.board_week), Tile.YELLOW, "renewals"),
                    number("${count(Due.MONTH)}", words(R.string.board_month), Tile.CYAN, "renewals"), number("${Reminders.due(state.tasks, now).size}", words(R.string.board_jobs_short), Tile.GREEN, "jobs"),
                )
                val tools = listOf(
                    WidgetTool(Ui.drawable.ic_person_search, words(R.string.board_clients), "clients", Tile.VIOLET), WidgetTool(Ui.drawable.ic_picture_as_pdf, words(R.string.board_policy_pdf), "pdfs", Tile.ORANGE),
                    WidgetTool(Ui.drawable.ic_document_scanner, words(R.string.board_scan), "scan", Tile.GREEN), WidgetTool(Ui.drawable.ic_badge, words(R.string.board_card_copies), "make/idcard", Tile.CYAN),
                )
                val date = "${Ages.weekday(now)}, ${now.day} ${Months.of(now).title.substringBefore(' ')}"
                val rows = if (size.width < 220) listOf(line(listOf(numbers[1], numbers[3]))) else listOfNotNull(line(numbers), if (size.height > 170) line(tools.map(::tool)) else null)
                frame(Ui.drawable.ic_wb_sunny, name.ifBlank { words(R.string.board_today) }, date, "hub").body(*rows.toTypedArray())
            }
        }
    }
}

/** Who has to renew next. */
class RenewalsBoard @Inject constructor(private val store: HubStore) : Board {
    override val provider: Class<out AppWidgetProvider> = RenewalsWidget::class.java
    override val title = R.string.board_renewals
    override val about = R.string.board_renewals_about
    override val guide = Guide.REMIND
    override val sizes = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(250f, 165f), SizeF(250f, 230f), SizeF(250f, 300f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val now = today()
        val list = state.coming(now)
        return { size ->
            with(kit) {
                val head = frame(Ui.drawable.ic_event_repeat, words(R.string.board_renewals), "", "renewals", WidgetButton(Ui.drawable.ic_add, words(R.string.board_add_policy), door("pdfs")))
                val room = ((size.height - 46) / 54).toInt().coerceAtLeast(1)
                if (list.isEmpty()) head.body(sentence(words(R.string.board_no_renewals), "hub", if (size.height > 150) Guide.RENEW else null)) else head.body(*list.take(room).map { c ->
                    val who = c.name.ifBlank { c.about }
                    val remind = WidgetButton(Ui.drawable.ic_chat, words(R.string.board_remind, who), door("remind/${c.id}"))
                    item(who, about(c), door("policy/${c.id}"), tile(c, now), badge = words(R.string.board_day_short, Renewals.left(c, now) ?: 0), first = remind)
                }.toTypedArray())
            }
        }
    }
}

/** The very next renewal, to be read from far away. */
class NextBoard @Inject constructor(private val store: HubStore) : Board {
    override val provider: Class<out AppWidgetProvider> = NextWidget::class.java
    override val title = R.string.board_next
    override val about = R.string.board_next_about
    override val guide = Guide.EVENT
    override val sizes = listOf(SizeF(100f, 100f), SizeF(180f, 100f), SizeF(180f, 170f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val now = today()
        val next = store.open().coming(now).firstOrNull()
        return { size ->
            with(kit) {
                if (next == null) bare().body(sentence(words(R.string.board_no_renewals), "hub", if (size.height > 150) Guide.RENEW else null)) else {
                    val left = Renewals.left(next, now) ?: 0
                    val name = words(when { left == 0 -> R.string.board_ends_today; left == 1 -> R.string.board_day_left; left == -1 -> R.string.board_day_ago; left < 0 -> R.string.board_days_ago; else -> R.string.board_days_left })
                    bare().body(line(listOf(number("${kotlin.math.abs(left)}", name, tile(next, now), "policy/${next.id}"))), sentence(listOf(next.name, next.about).filter { it.isNotBlank() }.distinct().joinToString("\n"), "policy/${next.id}"))
                }
            }
        }
    }
}

/** The open jobs. Each can be ticked off without opening the app. */
class JobsBoard @Inject constructor(private val store: HubStore) : Board {
    override val provider: Class<out AppWidgetProvider> = JobsWidget::class.java
    override val title = R.string.board_jobs
    override val about = R.string.board_jobs_about
    override val guide = Guide.JOBS
    override val sizes = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(180f, 165f), SizeF(250f, 165f), SizeF(250f, 230f), SizeF(250f, 300f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val now = today()
        val open = Reminders.open(state.tasks)
        return { size ->
            with(kit) {
                val head = frame(Ui.drawable.ic_checklist, words(R.string.board_jobs), if (open.isEmpty()) "" else if (open.size == 1) words(R.string.board_one_open) else words(R.string.board_open_jobs, open.size), "jobs", WidgetButton(Ui.drawable.ic_add, words(R.string.board_add_job), door("jobs/new")))
                val room = ((size.height - 46) / 54).toInt().coerceAtLeast(1)
                if (open.isEmpty()) head.body(sentence(words(R.string.board_no_jobs), "jobs/new", if (size.height > 150) Guide.JOBS else null)) else head.body(*open.take(room).map { t ->
                    val late = t.day?.let { it < now } == true
                    item(t.title, listOf(t.day?.words().orEmpty(), state.client(t.client)?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" \u00b7 "), door("jobs"), if (late) Tile.LATE else Tile.GREEN, badge = badge(t, now), first = WidgetButton(Ui.drawable.ic_check_circle, words(R.string.board_done, t.title), Tick.pending(context, t.id)))
                }.toTypedArray())
            }
        }
    }

    private fun WidgetKit.badge(t: Task, now: Day): String = when {
        t.day == now && t.minute >= 0 -> "%02d:%02d".format(t.minute / 60, t.minute % 60)
        else -> t.day?.let { words(R.string.board_day_short, it.count - now.count) } ?: "\u2022"
    }
}

/** What has come in this month. */
class LedgerBoard @Inject constructor(private val store: HubStore) : Board {
    override val provider: Class<out AppWidgetProvider> = LedgerWidget::class.java
    override val title = R.string.board_ledger
    override val about = R.string.board_ledger_about
    override val guide = Guide.LEDGER
    override val sizes = listOf(SizeF(110f, 100f), SizeF(180f, 100f), SizeF(250f, 100f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val book = state.books.firstOrNull { it.kind == BookKind.REGISTER } ?: state.books.firstOrNull()
        val month = Months.of(today())
        val totals = book?.let { Ledgers.totals(Ledgers.page(state.lines, it.id, month)) }
        return { size ->
            with(kit) {
                if (book == null || totals == null) bare().body(sentence(words(R.string.board_no_book), "books")) else {
                    val page = "book/${book.id}"
                    val income = number(Money.rupees(totals.income), words(R.string.board_income), Tile.GREEN, page)
                    val open = if (book.kind == BookKind.REGISTER) number("${totals.open}", words(R.string.board_unpaid), if (totals.open > 0) Tile.PINK else Tile.CYAN, page) else number("${totals.count}", words(R.string.board_lines), Tile.CYAN, page)
                    frame(Ui.drawable.ic_menu_book, if (size.width < 170) month.title.take(3) else book.title, if (size.width < 170) "" else month.title, page, WidgetButton(Ui.drawable.ic_edit_note, words(R.string.board_add_line), door("line/${book.id}"))).body(line(if (size.width < 170) listOf(income) else listOf(income, open)))
                }
            }
        }
    }
}

/** All portals, one tap away. */
class PortalsBoard @Inject constructor() : Board {
    override val provider: Class<out AppWidgetProvider> = PortalsWidget::class.java
    override val title = R.string.board_portals
    override val about = R.string.board_portals_about
    override val guide = Guide.KEYS
    override val sizes = listOf(SizeF(110f, 60f), SizeF(180f, 60f), SizeF(250f, 60f), SizeF(320f, 60f), SizeF(180f, 160f), SizeF(250f, 160f), SizeF(320f, 160f))
    override val changes: Flow<Any?> = emptyFlow()

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val tools = Portals.ALL.mapIndexed { i, p -> WidgetTool(sign(p), p.title.substringBefore(" account").removePrefix("NIC ").removePrefix("Star ").ifBlank { p.title }, "portal/${p.id}", Tile.entries[i % 6]) }
        return { size ->
            val across = (size.width / 62).toInt().coerceIn(2, 5)
            with(kit) { bare().body(*tools.chunked(across).filter { it.size == across }.take(if (size.height > 140) 2 else 1).map { r -> line(r.map(::tool)) }.toTypedArray()) }
        }
    }

    private fun sign(p: Portal): Int = when (p.id) {
        "ubportal" -> Ui.drawable.ic_policy
        "cd" -> Ui.drawable.ic_account_balance_wallet
        "pd" -> Ui.drawable.ic_account_balance
        "inspection" -> Ui.drawable.ic_photo_camera
        "atom" -> Ui.drawable.ic_event_repeat
        "star" -> Ui.drawable.ic_favorite
        "hitpa" -> Ui.drawable.ic_health_and_safety
        "parivahan" -> Ui.drawable.ic_directions_car
        "newindia" -> Ui.drawable.ic_shield
        "lic", "licdigital" -> Ui.drawable.ic_family_restroom
        "alertbox" -> Ui.drawable.ic_notifications_active
        else -> Ui.drawable.ic_language
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface StoreDoor {
    fun store(): HubStore
}

/** A job was ticked off in the widget. */
class Tick : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart.orEmpty()
        val store = EntryPointAccessors.fromApplication(context, StoreDoor::class.java).store()
        val open = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(MOST_MS) { store.tick(id) }
            } finally {
                open.finish()
            }
        }
    }

    companion object {
        private const val MOST_MS = 8_000L

        /** The number of the job is a part of the address, so that Android keeps the boxes of two jobs apart. */
        fun pending(context: Context, id: String): PendingIntent = PendingIntent.getBroadcast(context, 0, Intent(context, Tick::class.java).setData(Uri.fromParts("printnest-tick", id, null)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
