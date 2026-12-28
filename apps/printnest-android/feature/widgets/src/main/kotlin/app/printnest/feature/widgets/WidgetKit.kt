package app.printnest.feature.widgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.graphics.createBitmap
import app.printnest.core.data.Doors
import app.printnest.core.design.Guide
import app.printnest.render.design.DesignPainter
import app.printnest.render.design.PhotoShelf
import app.printnest.render.design.Typefaces
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.max

/** The colours of the small fields in a widget. By day they are light, at night they are deep. */
enum class Tile(@DrawableRes internal val ground: Int) {
    CYAN(R.drawable.widget_tile_cyan), PINK(R.drawable.widget_tile_pink), YELLOW(R.drawable.widget_tile_yellow), GREEN(R.drawable.widget_tile_green), ORANGE(R.drawable.widget_tile_orange), VIOLET(R.drawable.widget_tile_violet), LATE(R.drawable.widget_late),
}

/** A button with a picture and a word, which opens the page [page]. */
class WidgetTool(@DrawableRes val icon: Int, val name: String, val page: String, val tile: Tile)

/** A small button at the end of a line. [name] is for people who have the screen read to them. */
class WidgetButton(@DrawableRes val icon: Int, val name: String, val tap: PendingIntent)

/** One row of the home screen. Everything is a little smaller there, and only what counts is shown. */
val SizeF.low: Boolean get() = height < LOW

/** Three of five columns, or fewer. Letters and signs are a little smaller there, so that names and numbers are not cut off. */
val SizeF.slim: Boolean get() = width < SLIM

private const val LOW = 140f
private const val SLIM = 220f

/** A piece of a widget, and how many dp of the height it takes. */
class Piece(val views: RemoteViews, val high: Float)

/**
 * A widget that is put together from the top to the bottom. The home screen would cut a piece in two for which there is
 * no room any more, so such a piece stays out.
 */
class Sheet internal constructor(private val kit: WidgetKit, val views: RemoteViews, private val small: Boolean, private val wide: Float, private var room: Float) {
    private var pieces = 0

    /** True as soon as a piece had to stay out. */
    var full = false
        private set

    private fun put(part: RemoteViews, high: Float) {
        views.addView(R.id.widget_body, part)
        room -= high
        pieces++
    }

    /** Adds the first of [choices] that fits. The first piece of a widget always comes. */
    fun add(vararg choices: Piece) {
        val piece = choices.firstOrNull { it.high <= room } ?: choices.last().takeIf { pieces == 0 }
        if (piece == null) full = true else put(piece.views, piece.high)
    }

    /** Adds as many entries of a list as there is room for. */
    fun addAll(list: List<Piece>) {
        for (piece in list) {
            add(piece)
            if (full) return
        }
    }

    /** Fills what is left with a picture. */
    fun rest(guide: Guide) {
        if (room >= PICTURE_FROM) put(kit.rest(kit.picture(guide)), room)
    }

    /** Fills what is left with bars, the last of which stands out. */
    fun bars(values: List<Pair<String, Long>>) {
        if (room >= BARS_FROM) put(kit.rest(kit.bars(values, wide, room)), room)
    }

    /** Shows how far something is, from 0 to 1. */
    fun progress(part: Float?): Sheet = apply {
        views.setViewVisibility(R.id.widget_progress, if (part == null) View.GONE else View.VISIBLE)
        if (part != null) {
            views.setProgressBar(R.id.widget_progress, 100, (part * 100).toInt(), part <= 0f)
            room -= if (small) 4f else 8f
        }
    }

    private companion object {
        const val PICTURE_FROM = 52f
        const val BARS_FROM = 40f
    }
}

/** The pieces that all widgets are put together from. They are drawn by the home screen, not by this app, so there are only a few kinds of them. */
class WidgetKit(val context: Context) {
    /** Letters are larger on the phones of people who want them so. */
    private val letters = context.resources.configuration.fontScale
    private val pictures = ConcurrentHashMap<Guide, Bitmap>()

    fun words(@StringRes id: Int, vararg parts: Any): String = context.getString(id, *parts)
    fun door(page: String): PendingIntent = Doors.pending(context, page)

    /** Opens the phone with a number, ready to be called. */
    fun call(number: String): PendingIntent = PendingIntent.getActivity(context, 0, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun views(layout: Int) = RemoteViews(context.packageName, layout)

    /** The whole widget with its head: a sign or a small picture, two lines of text, and perhaps a button at the right. A tap on the head opens [page]. Without an [icon] the words get its place. */
    fun sheet(size: SizeF, @DrawableRes icon: Int, title: String, about: String, page: String, action: WidgetButton? = null, guide: Guide? = null): Sheet {
        val small = size.low || size.slim
        // In one row of the home screen there is only room for a second line when the letters are not large.
        val more = if (size.low && letters > USUAL) "" else about
        val views = views(if (small) R.layout.widget_frame_low else R.layout.widget_frame).apply {
            if (icon == 0) setViewVisibility(R.id.widget_icon, View.GONE) else setImageViewResource(R.id.widget_icon, icon)
            setTextViewText(R.id.widget_title, title)
            setTextViewText(R.id.widget_about, more)
            setViewVisibility(R.id.widget_about, if (more.isEmpty()) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.widget_head, door(page))
            if (guide != null && !small) {
                setViewVisibility(R.id.widget_icon, View.GONE)
                setViewVisibility(R.id.widget_picture, View.VISIBLE)
                setImageViewBitmap(R.id.widget_picture, picture(guide))
            }
            if (action != null) button(R.id.widget_action, action)
            removeAllViews(R.id.widget_body)
        }
        val head = if (small) max(34f, (LINE_14 + if (more.isEmpty()) 0f else LINE_11) * letters) else max(40f, (LINE_16 + if (more.isEmpty()) 0f else LINE_12) * letters)
        return Sheet(this, views, small, size.width - if (small) 16 else 20, size.height - head - if (small) 18 else 24)
    }

    /** A widget without a head, for buttons or for one large number. */
    fun bare(size: SizeF): Sheet = Sheet(this, views(R.layout.widget_bare).apply { removeAllViews(R.id.widget_body) }, size.low, size.width - 12, size.height - 12)

    /** Pieces side by side. All of them have the same width. */
    fun line(parts: List<Piece>): Piece = Piece(
        views(R.layout.widget_line).apply {
            removeAllViews(R.id.widget_line)
            parts.forEach { addView(R.id.widget_line, it.views) }
        },
        parts.maxOfOrNull { it.high } ?: 0f,
    )

    /** A tool with its name below it, or with [short] only its picture. When only two of them fit side by side, the letters are [small]. */
    fun tool(tool: WidgetTool, short: Boolean = false, small: Boolean = false): Piece = Piece(
        views(if (short) R.layout.widget_tool_low else R.layout.widget_tool).apply {
            setImageViewResource(R.id.widget_tool_icon, tool.icon)
            setInt(R.id.widget_tool_icon, "setBackgroundResource", tool.tile.ground)
            if (!short) setTextViewText(R.id.widget_tool_name, tool.name)
            if (!short && small) setTextViewTextSize(R.id.widget_tool_name, TypedValue.COMPLEX_UNIT_SP, 11f)
            setContentDescription(R.id.widget_tool, tool.name)
            setOnClickPendingIntent(R.id.widget_tool, door(tool.page))
        },
        if (short) 44f else 52f + LINE_12 * letters,
    )

    /**
     * One entry of a list. At its beginning stands a [badge] with a few letters, or an [icon]. The parts of [about] stand in
     * one line, the one that counts most at its beginning, and only as many as fit. In a narrow widget a long title takes two lines.
     */
    fun item(size: SizeF, title: String, about: List<String>, tap: PendingIntent, tile: Tile, badge: String = "", @DrawableRes icon: Int = 0, first: WidgetButton? = null, second: WidgetButton? = null): Piece {
        val buttons = listOfNotNull(first, second).size
        // What the edges of the widget, the sign at the beginning, the gap behind it and the buttons leave for the words.
        val room = if (size.slim) size.width - 23 - max(34f, wide(badge, 13f, bold = true) + 8) - buttons * 34 else size.width - (if (size.low) 26 else 30) - max(40f, wide(badge, 15f, bold = true) + 12) - buttons * 42
        val words = fitting(about.filter { it.isNotBlank() }, room, if (size.slim) 11f else 12f)
        val lines = if (size.slim && !size.low) ceil(wide(title, 13f, bold = true) * 1.03f / room).toInt().coerceIn(1, 2) else 1
        val high = if (size.slim) lines * LINE_13 + LINE_11 else LINE_14 + LINE_12
        return Piece(itemViews(size, title, words, tap, tile, badge, icon, first, second).apply { if (lines > 1) setInt(R.id.widget_item_title, "setMaxLines", lines) }, max(48f, high * letters + 6))
    }

    /** How wide [text] is, in dp. */
    private fun wide(text: String, size: Float, bold: Boolean = false): Float = Paint().apply { textSize = size * letters; if (bold) typeface = Typeface.DEFAULT_BOLD }.measureText(text)

    /** As many of [parts] as fit into one line. A number that is cut in two would say something wrong. */
    private fun fitting(parts: List<String>, room: Float, size: Float): String = parts.drop(1).fold(parts.firstOrNull().orEmpty() to true) { (line, more), part ->
        val longer = line + DOT + part
        if (more && wide(longer, size) * 1.02f <= room) longer to true else line to false
    }.first

    private fun itemViews(size: SizeF, title: String, about: String, tap: PendingIntent, tile: Tile, badge: String, @DrawableRes icon: Int, first: WidgetButton?, second: WidgetButton?): RemoteViews =
        views(if (size.slim) R.layout.widget_item_slim else R.layout.widget_item).apply {
            setTextViewText(R.id.widget_item_title, title)
            setTextViewText(R.id.widget_item_about, about)
            setViewVisibility(R.id.widget_item_about, if (about.isEmpty()) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.widget_item, tap)
            if (badge.isNotEmpty()) {
                setViewVisibility(R.id.widget_item_badge, View.VISIBLE)
                setTextViewText(R.id.widget_item_badge, badge)
                setInt(R.id.widget_item_badge, "setBackgroundResource", tile.ground)
                if (tile == Tile.LATE) setTextColor(R.id.widget_item_badge, context.getColor(R.color.widget_on_late))
            } else if (icon != 0) {
                setViewVisibility(R.id.widget_item_icon, View.VISIBLE)
                setImageViewResource(R.id.widget_item_icon, icon)
                setInt(R.id.widget_item_icon, "setBackgroundResource", tile.ground)
            }
            if (first != null) button(R.id.widget_item_first, first)
            if (second != null) button(R.id.widget_item_second, second)
        }

    private fun RemoteViews.button(id: Int, button: WidgetButton) {
        setViewVisibility(id, View.VISIBLE)
        setImageViewResource(id, button.icon)
        setContentDescription(id, button.name)
        setOnClickPendingIntent(id, button.tap)
    }

    /** A large number with a word below it. */
    fun number(value: String, name: String, tile: Tile, page: String, short: Boolean = false): Piece = Piece(
        views(if (short) R.layout.widget_number_low else R.layout.widget_number).apply {
            setTextViewText(R.id.widget_number_value, value)
            setTextViewText(R.id.widget_number_name, name)
            setInt(R.id.widget_number, "setBackgroundResource", tile.ground)
            if (tile == Tile.LATE) listOf(R.id.widget_number_value, R.id.widget_number_name).forEach { setTextColor(it, context.getColor(R.color.widget_on_late)) }
            setOnClickPendingIntent(R.id.widget_number, door(page))
        },
        if (short) 28f + LINE_11 * letters else 36f + LINE_12 * letters,
    )

    /** A sentence, for example in a widget that has nothing to show. It takes at most [most] lines. */
    fun sentence(size: SizeF, text: String, page: String, most: Int = 3): Piece {
        val pen = Paint().apply { textSize = 13f * letters }
        val wide = size.width - 28
        val lines = text.lines().sumOf { ceil(pen.measureText(it) * 1.08f / wide).toInt().coerceAtLeast(1) }.coerceAtMost(most)
        return Piece(
            views(R.layout.widget_words).apply {
                setTextViewText(R.id.widget_words, text)
                setInt(R.id.widget_words, "setMaxLines", most)
                setOnClickPendingIntent(R.id.widget_words, door(page))
            },
            8f + lines * LINE_13 * letters,
        )
    }

    internal fun rest(picture: Bitmap): RemoteViews = views(R.layout.widget_rest).apply { setImageViewBitmap(R.id.widget_rest, picture) }

    /** A guide as a picture. Widgets may only hold small ones. */
    internal fun picture(guide: Guide): Bitmap = pictures.getOrPut(guide) {
        createBitmap(PICTURE, (PICTURE * Guide.HEIGHT / Guide.WIDTH).toInt()).also { DesignPainter(Typefaces.of(context), PhotoShelf(context, { File(it) }, 1)).draw(Canvas(it), guide.draw(0.97f), PICTURE / Guide.WIDTH) }
    }

    /** The colours of the bars can be seen by day and at night, because the home screen does not ask for a new picture when it gets dark. */
    internal fun bars(values: List<Pair<String, Long>>, wide: Float, high: Float): Bitmap {
        val out = createBitmap((wide * FINE).toInt().coerceAtLeast(1), ((high - 4) * FINE).toInt().coerceAtLeast(1))
        val canvas = Canvas(out)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 11f * FINE }
        val foot = 15f * FINE
        val most = values.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        val each = out.width / values.size.coerceAtLeast(1).toFloat()
        values.forEachIndexed { i, (name, value) ->
            val tall = max((out.height - foot) * value / most, 3f * FINE)
            pen.color = if (i == values.lastIndex) STRONG else QUIET
            canvas.drawRoundRect(each * (i + 0.2f), out.height - foot - tall, each * (i + 0.8f), out.height - foot, 5f * FINE, 5f * FINE, pen)
            pen.color = WORDS
            canvas.drawText(name, each * (i + 0.5f), out.height - 3f * FINE, pen)
        }
        return out
    }

    private companion object {
        const val PICTURE = 320

        const val DOT = " \u00b7 "
        const val USUAL = 1.05f
        const val FINE = 2f
        const val LINE_16 = 21.5f
        const val LINE_14 = 19f
        const val LINE_13 = 17.7f
        const val LINE_12 = 16.2f
        const val LINE_11 = 15f
        const val STRONG = 0xFF1C93C4.toInt()
        const val QUIET = 0xFF9DB9CB.toInt()
        const val WORDS = 0xFF7C8A98.toInt()
    }
}
