package app.printnest.feature.widgets

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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

/** The colours of the small fields in a widget. By day they are light, at night they are deep. */
enum class Tile(@DrawableRes internal val ground: Int) {
    CYAN(R.drawable.widget_tile_cyan), PINK(R.drawable.widget_tile_pink), YELLOW(R.drawable.widget_tile_yellow), GREEN(R.drawable.widget_tile_green), ORANGE(R.drawable.widget_tile_orange), VIOLET(R.drawable.widget_tile_violet), LATE(R.drawable.widget_late),
}

/** A round button with a picture and a word, which opens the page [page]. */
class WidgetTool(@DrawableRes val icon: Int, val name: String, val page: String, val tile: Tile)

/** A small button at the end of a line. [name] is for people who have the screen read to them. */
class WidgetButton(@DrawableRes val icon: Int, val name: String, val tap: PendingIntent)

/** The pieces that all widgets are put together from. They are drawn by the home screen, not by this app, so there are only a few kinds of them. */
class WidgetKit(val context: Context) {
    fun words(@StringRes id: Int, vararg parts: Any): String = context.getString(id, *parts)
    fun door(page: String): PendingIntent = Doors.pending(context, page)
    private fun views(layout: Int) = RemoteViews(context.packageName, layout)

    /** The whole widget with its head: a picture, two lines of text, and perhaps a button at the right. A tap on the head opens [page]. */
    fun frame(@DrawableRes icon: Int, title: String, about: String, page: String, action: WidgetButton? = null): RemoteViews = views(R.layout.widget_frame).apply {
        setImageViewResource(R.id.widget_icon, icon)
        setTextViewText(R.id.widget_title, title)
        setTextViewText(R.id.widget_about, about)
        setViewVisibility(R.id.widget_about, if (about.isEmpty()) View.GONE else View.VISIBLE)
        setOnClickPendingIntent(R.id.widget_head, door(page))
        if (action != null) button(R.id.widget_action, action)
        removeAllViews(R.id.widget_body)
    }

    /** A widget without a head, for a single line of buttons. */
    fun bare(): RemoteViews = views(R.layout.widget_bare).apply { removeAllViews(R.id.widget_body) }

    fun RemoteViews.body(vararg parts: RemoteViews) = apply { parts.forEach { addView(R.id.widget_body, it) } }

    /** Shows how far something is, from 0 to 1. */
    fun RemoteViews.progress(part: Float?) = apply {
        setViewVisibility(R.id.widget_progress, if (part == null) View.GONE else View.VISIBLE)
        if (part != null) setProgressBar(R.id.widget_progress, 100, (part * 100).toInt(), part <= 0f)
    }

    fun line(parts: List<RemoteViews>): RemoteViews = views(R.layout.widget_line).apply {
        removeAllViews(R.id.widget_line)
        parts.forEach { addView(R.id.widget_line, it) }
    }

    fun tool(tool: WidgetTool): RemoteViews = views(R.layout.widget_tool).apply {
        setImageViewResource(R.id.widget_tool_icon, tool.icon)
        setInt(R.id.widget_tool_icon, "setBackgroundResource", tool.tile.ground)
        setTextViewText(R.id.widget_tool_name, tool.name)
        setContentDescription(R.id.widget_tool, tool.name)
        setOnClickPendingIntent(R.id.widget_tool, door(tool.page))
    }

    /** One entry of a list. At its beginning stands a [badge] with a few letters, or an [icon]. */
    fun item(title: String, about: String, tap: PendingIntent, tile: Tile, badge: String = "", @DrawableRes icon: Int = 0, first: WidgetButton? = null, second: WidgetButton? = null): RemoteViews = views(R.layout.widget_item).apply {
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
    fun number(value: String, name: String, tile: Tile, page: String): RemoteViews = views(R.layout.widget_number).apply {
        setTextViewText(R.id.widget_number_value, value)
        setTextViewText(R.id.widget_number_name, name)
        setInt(R.id.widget_number, "setBackgroundResource", tile.ground)
        if (tile == Tile.LATE) listOf(R.id.widget_number_value, R.id.widget_number_name).forEach { setTextColor(it, context.getColor(R.color.widget_on_late)) }
        setOnClickPendingIntent(R.id.widget_number, door(page))
    }

    /** A sentence for a widget that has nothing to show, with one of the guides above it when there is room. */
    fun sentence(text: String, page: String, guide: Guide? = null): RemoteViews = views(R.layout.widget_words).apply {
        setTextViewText(R.id.widget_words_text, text)
        setOnClickPendingIntent(R.id.widget_words, door(page))
        if (guide != null) {
            setViewVisibility(R.id.widget_words_picture, View.VISIBLE)
            setImageViewBitmap(R.id.widget_words_picture, picture(guide))
        }
    }

    /** A guide as a picture. Widgets may only hold small ones. */
    private fun picture(guide: Guide): Bitmap = createBitmap(PICTURE, (PICTURE * Guide.HEIGHT / Guide.WIDTH).toInt()).also { DesignPainter(Typefaces.of(context), PhotoShelf(context, { File(it) }, 1)).draw(Canvas(it), guide.draw(0.97f), PICTURE / Guide.WIDTH) }

    private companion object {
        const val PICTURE = 320
    }
}
