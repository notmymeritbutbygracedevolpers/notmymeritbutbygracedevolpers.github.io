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
import app.printnest.feature.widgets.Piece
import app.printnest.feature.widgets.ROWS
import app.printnest.feature.widgets.Tile
import app.printnest.feature.widgets.WidgetButton
import app.printnest.feature.widgets.WidgetKit
import app.printnest.feature.widgets.WidgetTool
import app.printnest.feature.widgets.low
import app.printnest.feature.widgets.rows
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
    override val sizes = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(180f, 165f), SizeF(250f, 165f), SizeF(250f, 215f), SizeF(250f, 265f), SizeF(250f, 320f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val now = today()
        val name = prefs.now().name
        val groups = Renewals.groups(state.contracts, now)
        fun count(vararg due: Due) = due.sumOf { groups[it].orEmpty().size }
        return { size ->
            with(kit) {
                val low = size.low
                val numbers = listOf(
                    number("${count(Due.LATE)}", words(R.string.board_ended), if (count(Due.LATE) > 0) Tile.PINK else Tile.CYAN, "renewals", low), number("${count(Due.TODAY, Due.WEEK)}", words(R.string.board_week), Tile.YELLOW, "renewals", low),
                    number("${count(Due.MONTH)}", words(R.string.board_month), Tile.CYAN, "renewals", low), number("${Reminders.due(state.tasks, now).size}", words(R.string.board_jobs_short), Tile.GREEN, "jobs", low),
                )
                val tools = listOf(
                    WidgetTool(Ui.drawable.ic_person_search, words(R.string.board_clients), "clients", Tile.VIOLET), WidgetTool(Ui.drawable.ic_picture_as_pdf, words(R.string.board_policy_pdf), "pdfs", Tile.ORANGE),
                    WidgetTool(Ui.drawable.ic_document_scanner, words(R.string.board_scan), "scan", Tile.GREEN), WidgetTool(Ui.drawable.ic_badge, words(R.string.board_card_copies), "make/idcard", Tile.CYAN),
                ).take(if (size.width < 220) 3 else 4)
                val date = "${Ages.weekday(now)}, ${now.day} ${Months.of(now).title.substringBefore(' ')}"
                val sheet = sheet(size, Ui.drawable.ic_wb_sunny, name.ifBlank { words(R.string.board_today) }, date, "hub", guide = guide)
                sheet.add(line(if (size.width < 220) listOf(numbers[1], numbers[3]) else numbers))
                // The buttons stay at the lower end. What is left above them belongs to the next renewals.
                val more = ((size.height - ROOM_FOR_TOOLS) / ROOM_FOR_ONE).toInt().coerceAtLeast(0)
                state.coming(now).take(more).forEach { sheet.add(entry(state, it, now, size)) }
                sheet.add(line(tools.map { tool(it) }), line(tools.map { tool(it, short = true) }))
                sheet.views
            }
        }
    }

    private companion object {
        const val ROOM_FOR_TOOLS = 210f
        const val ROOM_FOR_ONE = 50f
    }
}

/** A renewal with its days, a button for a message and, on a wide home screen, one for a call. */
private fun WidgetKit.entry(state: HubState, c: Contract, now: Day, size: SizeF): Piece {
    val who = c.name.ifBlank { c.about }
    val left = Renewals.left(c, now) ?: 0
    val number = (listOf(c.phone) + state.client(c.client)?.phones.orEmpty()).firstOrNull { it.isNotBlank() }
    val remind = WidgetButton(Ui.drawable.ic_chat, words(R.string.board_remind, who), door("remind/${c.id}"))
    val dial = number?.takeIf { size.width >= WIDE }?.let { WidgetButton(Ui.drawable.ic_call, words(R.string.board_call, who), call(it)) }
    return item(who, about(c), door("policy/${c.id}"), tile(c, now), badge = if (left == 0 && size.width >= 250) words(R.string.board_today) else words(R.string.board_day_short, left), first = remind, second = dial)
}

private const val WIDE = 290f

/** The sizes of widgets with a list. The higher they are, the more entries there are. */
private val LISTS = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(320f, 100f), SizeF(180f, 165f), SizeF(250f, 165f), SizeF(320f, 165f), SizeF(180f, 215f), SizeF(250f, 215f), SizeF(320f, 215f), SizeF(250f, 265f), SizeF(320f, 265f), SizeF(250f, 320f), SizeF(320f, 320f))

/** Who has to renew next. */
class RenewalsBoard @Inject constructor(private val store: HubStore) : Board {
    override val provider: Class<out AppWidgetProvider> = RenewalsWidget::class.java
    override val title = R.string.board_renewals
    override val about = R.string.board_renewals_about
    override val guide = Guide.REMIND
    override val sizes = LISTS
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val now = today()
        val list = state.coming(now)
        return { size ->
            with(kit) {
                val week = list.count { (Renewals.left(it, now) ?: LATER) in 0..7 }
                val head = sheet(size, Ui.drawable.ic_event_repeat, words(R.string.board_renewals), if (size.low || week == 0) "" else words(R.string.board_this_week, week), "renewals", WidgetButton(Ui.drawable.ic_add, words(R.string.board_add_policy), door("pdfs")), guide)
                if (list.isEmpty()) head.add(sentence(size, words(R.string.board_no_renewals), "hub", if (size.low) 2 else 3)) else head.addAll(list.map { entry(state, it, now, size) })
                head.rest(Guide.RENEW)
                head.views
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
    override val sizes = listOf(SizeF(100f, 100f), SizeF(180f, 100f), SizeF(100f, 165f), SizeF(180f, 165f), SizeF(180f, 215f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val now = today()
        val next = store.open().coming(now).firstOrNull()
        return { size ->
            with(kit) {
                val sheet = bare(size)
                if (next == null) sheet.add(sentence(size, words(R.string.board_no_renewals), "hub", if (size.low) 4 else 5)) else {
                    val left = Renewals.left(next, now) ?: 0
                    val name = words(when { left == 0 -> R.string.board_last_day; left == 1 -> R.string.board_day_left; left == -1 -> R.string.board_day_ago; left < 0 -> R.string.board_days_ago; else -> R.string.board_days_left })
                    val days = if (left == 0) words(R.string.board_today) else "${kotlin.math.abs(left)}"
                    sheet.add(line(listOf(number(days, name, tile(next, now), "policy/${next.id}"))))
                    val lines = listOf(next.name, next.about).filter { it.isNotBlank() }.distinct()
                    sheet.add(sentence(size, lines.take(if (size.low) 1 else 2).joinToString("\n"), "policy/${next.id}", if (size.low) 1 else 2))
                }
                sheet.rest(Guide.REMIND)
                sheet.views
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
    override val sizes = LISTS
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val now = today()
        val open = Reminders.open(state.tasks)
        return { size ->
            with(kit) {
                val count = if (open.isEmpty()) "" else if (open.size == 1) words(R.string.board_one_open) else words(R.string.board_open_jobs, open.size)
                val head = sheet(size, Ui.drawable.ic_checklist, words(R.string.board_jobs), if (size.low) "" else count, "jobs", WidgetButton(Ui.drawable.ic_add, words(R.string.board_add_job), door("jobs/new")), guide)
                if (open.isEmpty()) head.add(sentence(size, words(R.string.board_no_jobs), "jobs/new", if (size.low) 2 else 3)) else head.addAll(
                    open.map { t ->
                        val late = t.day?.let { it < now } == true
                        val about = listOf(t.day?.words().orEmpty(), state.client(t.client)?.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
                        val done = WidgetButton(Ui.drawable.ic_check_circle, words(R.string.board_done, t.title), Tick.pending(context, t.id))
                        item(t.title, about, door("jobs"), if (late) Tile.LATE else Tile.GREEN, badge = badge(t, now), first = done)
                    },
                )
                head.rest(guide)
                head.views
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
    override val sizes = listOf(SizeF(110f, 100f), SizeF(180f, 100f), SizeF(250f, 100f), SizeF(180f, 165f), SizeF(250f, 165f), SizeF(250f, 215f), SizeF(320f, 165f), SizeF(320f, 215f))
    override val changes: Flow<Any?> = store.ready

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val state = store.open()
        val book = state.books.firstOrNull { it.kind == BookKind.REGISTER } ?: state.books.firstOrNull()
        val month = Months.of(today())
        val totals = book?.let { Ledgers.totals(Ledgers.page(state.lines, it.id, month)) }
        return { size ->
            with(kit) {
                if (book == null || totals == null) return@with bare(size).also { it.add(sentence(size, words(R.string.board_no_book), "books")); it.rest(guide) }.views
                val page = "book/${book.id}"
                val slim = size.width < 170
                val income = number(Money.rupees(totals.income), words(R.string.board_income), Tile.GREEN, page, size.low)
                val open = if (book.kind == BookKind.REGISTER) number("${totals.open}", words(R.string.board_unpaid), if (totals.open > 0) Tile.PINK else Tile.CYAN, page, size.low) else number("${totals.count}", words(R.string.board_lines), Tile.CYAN, page, size.low)
                val write = WidgetButton(Ui.drawable.ic_edit_note, words(R.string.board_add_line), door("line/${book.id}"))
                val sheet = sheet(size, Ui.drawable.ic_menu_book, if (slim) month.title.take(3) else book.title, if (slim) "" else month.title, page, write, guide)
                sheet.add(line(if (slim) listOf(income) else listOf(income, open)))
                sheet.bars(Ledgers.year(state.lines, book.id, month).takeLast(6).map { (m, t) -> m.title.take(3) to t.income })
                sheet.views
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
    override val sizes = ROWS
    override val changes: Flow<Any?> = emptyFlow()

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val tools = Portals.ALL.mapIndexed { i, p -> WidgetTool(sign(p), short(p), "portal/${p.id}", Tile.entries[i % 6]) }
        return { size -> kit.rows(size, tools, guide) }
    }

    /** A name that fits below a button. */
    private fun short(p: Portal): String = when (p.id) {
        "cd" -> "CD"
        "pd" -> "PD"
        "inspection" -> "Inspect"
        "atom" -> "Star Atom"
        "star" -> "Star"
        "hitpa" -> "HITPA"
        "parivahan" -> "RTO"
        "newindia" -> "New India"
        "licdigital" -> "LIC app"
        else -> p.title.removePrefix("NIC ")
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
