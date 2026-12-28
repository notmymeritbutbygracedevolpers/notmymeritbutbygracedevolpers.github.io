package app.printnest

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as Paper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.core.design.Guide
import app.printnest.core.parts.GuideArt
import app.printnest.feature.widgets.Board
import app.printnest.feature.widgets.WidgetKit
import kotlin.math.ceil
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import app.printnest.feature.widgets.R as Widgets

/** Widgets are drawn by the home screen, which only knows a few kinds of views. Here each of them is built in the same way, in all of its sizes. */
@RunWith(AndroidJUnit4::class)
class BoardsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val context get() = Support.context
    private val name = if (Support.context.packageName.endsWith(".hub")) "hub" else "nest"
    private val boards by lazy { Support.hooks.boards().sortedBy { it.provider.simpleName } }

    /** What the user has named: the printer, and the document that it is printing. */
    private val names by lazy {
        runBlocking { Support.hooks.printers().printers.first().map { it.displayName } + Support.hooks.jobs().jobs.first().map { context.getString(Widgets.string.widget_printing, it.state.label, it.title) } }.toSet()
    }

    @Test
    fun everyWidgetIsDrawnInAllSizes() = runBlocking {
        assertTrue("each edition has widgets", boards.size >= if (name == "hub") 6 else 3)
        val wrong = mutableListOf<String>()
        for (night in listOf(false, true)) {
            val pictures = boards.flatMap { board -> drawn(board, night, letters = 1f).map { (size, view, picture) ->
                val called = "${board.provider.simpleName} ${size.width.toInt()} x ${size.height.toInt()}"
                assertTrue("$called is empty", colours(picture) > 12)
                wrong += cut(view).map { "$called, cut off: $it" } + shortened(view).map { "$called, shortened: $it" }
                called to picture
            } }
            pictures.chunked(EACH).forEachIndexed { i, some -> Support.save(board(some, if (night) 0xFF1B2838.toInt() else 0xFF8FB3CC.toInt()), "$name-widgets-${if (night) "dark" else "light"}-${i + 1}") }
        }
        assertEquals(emptyList<String>(), wrong.distinct())
    }

    /** Many people have set larger letters on their phone. Then a widget shows less, but nothing is cut in two. */
    @Test
    fun largeLettersFitToo() = runBlocking {
        val wrong = listOf(1.15f, 1.3f).flatMap { letters -> boards.flatMap { board -> drawn(board, night = false, letters).flatMap { (size, view, _) -> cut(view).map { "${board.provider.simpleName} $size, letters x $letters: $it" } } } }
        assertEquals(emptyList<String>(), wrong)
    }

    private data class Drawn(val size: SizeF, val view: View, val picture: Bitmap)

    private suspend fun drawn(board: Board, night: Boolean, letters: Float): List<Drawn> {
        val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val look = context.createConfigurationContext(Configuration(context.resources.configuration).apply { uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or mode; fontScale = letters })
        val density = look.resources.displayMetrics.density
        val draw = board.look(WidgetKit(look))
        return board.sizes.map { size ->
            val picture = Bitmap.createBitmap((size.width * density).toInt(), (size.height * density).toInt(), Bitmap.Config.ARGB_8888)
            lateinit var view: View
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                view = draw(size).apply(look, FrameLayout(look))
                view.measure(View.MeasureSpec.makeMeasureSpec(picture.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(picture.height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, picture.width, picture.height)
                view.draw(Canvas(picture))
            }
            Drawn(size, view, picture)
        }
    }

    /** Every part that reaches over the edge of the one it lies in, by more than a hair. */
    private fun cut(view: View): List<String> {
        if (view !is ViewGroup) return emptyList()
        val hair = view.resources.displayMetrics.density
        return (0 until view.childCount).map(view::getChildAt).filter { it.visibility == View.VISIBLE }.flatMap { part ->
            val over = maxOf(part.bottom - view.height, part.right - view.width, -part.top, -part.left)
            val called = if (part.id == View.NO_ID) part.javaClass.simpleName else view.resources.getResourceEntryName(part.id)
            (if (over > hair) listOf("$called by ${(over / hair).toInt()} dp") else emptyList()) + cut(part)
        }
    }

    /**
     * The words that end in dots although they are the app's own, or the first thing that a line has to say. Titles of
     * jobs, files and printers can be of any length, so they may be shortened.
     */
    private fun shortened(view: View): List<String> = when (view) {
        is ViewGroup -> (0 until view.childCount).map(view::getChildAt).filter { it.visibility == View.VISIBLE }.flatMap(::shortened)
        is TextView -> {
            val lines = view.layout
            val hidden = if (lines == null || lines.lineCount == 0) 0 else lines.getEllipsisCount(lines.lineCount - 1)
            val called = if (view.id == View.NO_ID) "" else view.resources.getResourceEntryName(view.id)
            val seen = view.text.length - hidden
            val given = called == "widget_item_title" || (called in setOf("widget_title", "widget_about") && view.text.toString() in names)
            if (hidden == 0 || given || (called == "widget_item_about" && seen > view.text.toString().substringBefore(" \u00b7 ").length)) emptyList() else listOf("$called: ${view.text}")
        }
        else -> emptyList()
    }

    private fun colours(b: Bitmap): Int = (0 until b.height step 3).flatMap { y -> (0 until b.width step 3).map { x -> b.getPixel(x, y) } }.toSet().size

    /** All of them side by side, on a ground like that of a home screen. */
    private fun board(pictures: List<Pair<String, Bitmap>>, ground: Int): Bitmap {
        val columns = 4
        val wide = pictures.maxOf { it.second.width } + GAP
        val rows = pictures.chunked(columns)
        val heights = rows.map { r -> r.maxOf { it.second.height } + GAP * 2 }
        val out = Bitmap.createBitmap(wide * columns + GAP, heights.sum() + GAP, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out).apply { drawColor(ground) }
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = GAP * 0.6f }
        var top = GAP
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, (title, picture) ->
                canvas.drawText(title, GAP + c * wide.toFloat(), top + GAP * 0.6f, pen)
                canvas.drawBitmap(picture, GAP + c * wide.toFloat(), top + GAP.toFloat(), null)
            }
            top += heights[r]
        }
        val scale = (BIGGEST.toFloat() / maxOf(out.width, out.height)).coerceAtMost(1f)
        return if (scale == 1f) out else Bitmap.createScaledBitmap(out, ceil(out.width * scale).toInt(), ceil(out.height * scale).toInt(), true)
    }

    /** The pictures of the widgets are shown in the app too. In a low and wide box such a picture was once drawn over the text around it. */
    @Test
    fun aGuideKeepsItsShapeInAnyBox() {
        app.runOnUiThread { app.activity.setContent { Box(Modifier.fillMaxSize().background(Paper.White)) { GuideArt(Guide.LINK, Modifier.testTag("box").width(320.dp).height(60.dp), moving = false) } } }
        val box = app.onNodeWithTag("box").captureToImage().asAndroidBitmap()
        assertEquals("the box is as large as it was asked for", 320f / 60f, box.width / box.height.toFloat(), 0.05f)
        // The picture is 96 wide when it is 60 high. It stands in the middle, and nothing is drawn beside it.
        val drawn = (0 until box.width).filter { x -> (0 until box.height).any { y -> box.getPixel(x, y) != Color.WHITE } }
        assertTrue("something is drawn", drawn.isNotEmpty())
        assertTrue("from ${drawn.first()} to ${drawn.last()} of ${box.width}", drawn.first() >= box.width * 0.34f && drawn.last() <= box.width * 0.66f)
    }

    /** One of them really goes to the home screen of the phone, through the button of the app. */
    @Test
    fun aWidgetStandsOnTheHomeScreen() {
        val manager = AppWidgetManager.getInstance(context)
        assumeTrue("the home screens of these test phones differ too much before Android 13", Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && manager.isRequestPinAppWidgetSupported)
        val walk = Walker(app, name)
        val board = boards.first { it.provider.simpleName in setOf("RenewalsWidget", "ToolsWidget") }
        val part = ComponentName(context, board.provider)
        app.waitForIdle()
        app.runOnUiThread { manager.requestPinAppWidget(part, null, null) }
        val add = checkNotNull(walk.outside("add( to home screen| automatically| widget)?", 30)) { "the home screen does not ask" }
        Support.screenshot("$name-widget-question")
        add.click()
        val end = System.currentTimeMillis() + 30_000
        while (manager.getAppWidgetIds(part).isEmpty() && System.currentTimeMillis() < end) Thread.sleep(300)
        assertTrue("the widget did not arrive", manager.getAppWidgetIds(part).isNotEmpty())
        walk.device.pressHome()
        Thread.sleep(3_000)
        Support.screenshot("$name-widget-home")
        walk.device.swipe(walk.device.displayWidth * 9 / 10, walk.device.displayHeight / 2, walk.device.displayWidth / 10, walk.device.displayHeight / 2, 20)
        Thread.sleep(1_500)
        Support.screenshot("$name-widget-home-2")
    }

    private companion object {
        const val GAP = 60
        const val EACH = 28
        const val BIGGEST = 2600
    }
}
