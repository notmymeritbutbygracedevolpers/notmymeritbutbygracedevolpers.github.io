package app.printnest.feature.widgets

import android.appwidget.AppWidgetProvider
import android.util.SizeF
import android.widget.RemoteViews
import app.printnest.core.data.JobRepository
import app.printnest.core.data.RecentDao
import app.printnest.core.design.Guide
import app.printnest.print.service.ActivePrinter
import app.printnest.render.DocumentKind
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import app.printnest.core.ui.R as Ui

/** The printer, the job that is running, and the four things that are done most. */
class PrinterBoard @Inject constructor(private val active: ActivePrinter, private val jobs: JobRepository) : Board {
    override val provider: Class<out AppWidgetProvider> = PrinterWidget::class.java
    override val title = R.string.widget_printer
    override val about = R.string.widget_printer_about
    override val guide = Guide.PRINT_COLOR
    override val sizes = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(320f, 100f), SizeF(180f, 165f), SizeF(250f, 165f), SizeF(250f, 215f), SizeF(320f, 215f))
    override val changes: Flow<Any?> = combine(active.printer, jobs.jobs) { printer, all -> printer?.displayName to all.filter { !it.state.finished }.map { Triple(it.id, it.state, it.sheetsDone) } }

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val printer = active.printer.first()
        val running = jobs.jobs.first().firstOrNull { !it.state.finished }
        val about = when {
            running != null -> kit.words(R.string.widget_printing, running.state.label, running.title)
            printer == null -> kit.words(R.string.widget_no_printer)
            else -> kit.words(R.string.widget_ready_to_print)
        }
        val tools = QuickTools(kit)
        return { size ->
            val head = kit.sheet(size, Ui.drawable.ic_print_fill, printer?.displayName ?: kit.words(R.string.widget_printer), about, if (running != null) "queue" else if (printer == null) "add" else "home", guide = guide).progress(running?.progress)
            tools.first.chunked(if (size.slim) 3 else if (size.width < 300) 4 else 5).take(if (size.low) 1 else 2).forEach { row -> head.add(kit.line(row.map { kit.tool(it) }), kit.line(row.map { kit.tool(it, short = true) })) }
            head.views
        }
    }
}

/** Every tool that a widget can offer. */
internal class QuickTools(kit: WidgetKit) {
    val pdf = WidgetTool(Ui.drawable.ic_picture_as_pdf, kit.words(R.string.widget_pdf), "pdfs", Tile.CYAN)
    val photos = WidgetTool(Ui.drawable.ic_photo_library, kit.words(R.string.widget_photos), "photos", Tile.PINK)
    val scan = WidgetTool(Ui.drawable.ic_document_scanner, kit.words(R.string.widget_scan), "scan", Tile.GREEN)
    val cover = WidgetTool(Ui.drawable.ic_policy, kit.words(R.string.widget_cover), "cover", Tile.ORANGE)
    private val magnifier = WidgetTool(Ui.drawable.ic_zoom_in, kit.words(R.string.widget_magnifier), "magnifier", Tile.YELLOW)
    private val cards = WidgetTool(Ui.drawable.ic_badge, kit.words(R.string.widget_cards), "make/idcard", Tile.CYAN)
    private val passport = WidgetTool(Ui.drawable.ic_id_card, kit.words(R.string.widget_passport), "make/passport", Tile.PINK)
    private val funeral = WidgetTool(Ui.drawable.ic_local_florist, kit.words(R.string.widget_funeral), "make/memorial", Tile.VIOLET)
    private val tools = WidgetTool(Ui.drawable.ic_merge, kit.words(R.string.widget_pdf_tools), "tools", Tile.ORANGE)
    private val web = WidgetTool(Ui.drawable.ic_language, kit.words(R.string.widget_web), "web", Tile.GREEN)

    val first: List<WidgetTool> = listOf(pdf, photos, scan, cover, cards, magnifier, passport, funeral, tools, web)
    val all: List<WidgetTool> = listOf(scan, magnifier, photos, cards, passport, funeral, cover, pdf, tools, web)
}

/** One or more lines of tools. The wider and higher it is pulled, the more of them there are. */
class ToolsBoard @Inject constructor() : Board {
    override val provider: Class<out AppWidgetProvider> = ToolsWidget::class.java
    override val title = R.string.widget_tools
    override val about = R.string.widget_tools_about
    override val guide = Guide.SCAN_GLASS
    override val sizes = ROWS
    override val changes: Flow<Any?> = emptyFlow()

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val tools = QuickTools(kit).all
        return { size -> kit.rows(size, tools, guide) }
    }
}

/** The sizes of widgets that hold nothing but buttons. */
val ROWS: List<SizeF> = listOf(60f, 90f, 160f, 235f).flatMap { high -> listOf(110f, 180f, 250f, 320f).map { wide -> SizeF(wide, high) } }.filter { it.height < 200 || it.width > 200 }

/** As many full rows of [tools] as there is room for. In the lowest size they have no names, and in a large one a picture fills what is left. */
fun WidgetKit.rows(size: SizeF, tools: List<WidgetTool>, guide: Guide): RemoteViews {
    val sheet = bare(size)
    val across = (size.width / 62).toInt().coerceIn(2, 5)
    for (row in tools.chunked(across).filter { it.size == across }) {
        sheet.add(line(row.map { tool(it, small = size.width < 120) }), line(row.map { tool(it, short = true) }))
        if (sheet.full) break
    }
    if (!sheet.full) sheet.rest(guide)
    return sheet.views
}

/** The documents that were opened or downloaded last, each with a button to print and one to send. */
class NewestBoard @Inject constructor(private val recents: RecentDao) : Board {
    override val provider: Class<out AppWidgetProvider> = NewestWidget::class.java
    override val title = R.string.widget_newest
    override val about = R.string.widget_newest_about
    override val guide = Guide.FILES
    override val sizes = listOf(SizeF(180f, 100f), SizeF(250f, 100f), SizeF(250f, 165f), SizeF(250f, 230f), SizeF(250f, 300f))
    override val changes: Flow<Any?> = recents.latest()

    override suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews {
        val list = recents.latest().first()
        return { size ->
            with(kit) {
                val head = sheet(size, Ui.drawable.ic_picture_as_pdf, words(if (size.slim) R.string.widget_newest_short else R.string.widget_newest), "", "files", WidgetButton(Ui.drawable.ic_document_scanner, words(R.string.widget_scan), door("scan")), guide)
                if (list.isEmpty()) head.add(sentence(size, words(R.string.widget_nothing_new), "files", if (size.low) 2 else 3)) else head.addAll(
                    list.mapIndexed { i, r ->
                        val icon = if (r.kind == DocumentKind.PHOTO.name) Ui.drawable.ic_image else Ui.drawable.ic_description
                        val print = WidgetButton(Ui.drawable.ic_print, words(R.string.widget_print, r.title), door("preview/${r.documentId}"))
                        val send = WidgetButton(Ui.drawable.ic_chat, words(R.string.widget_send, r.title), door("send/${r.documentId}"))
                        item(size, r.title, listOf(if (r.pages == 1) words(R.string.widget_one_page) else words(R.string.widget_pages, r.pages)), door("preview/${r.documentId}"), Tile.entries[i % 6], icon = icon, first = print, second = if (size.slim) null else send)
                    },
                )
                head.rest(guide)
                head.views
            }
        }
    }
}
