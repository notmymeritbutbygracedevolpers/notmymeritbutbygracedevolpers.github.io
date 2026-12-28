package app.printnest.feature.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.StringRes
import app.printnest.core.design.Guide
import app.printnest.print.service.news.OnWake
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One kind of widget: how it is called, when it changes, and how it is drawn. */
interface Board {
    /** The class that Android knows it by. */
    val provider: Class<out AppWidgetProvider>

    @get:StringRes val title: Int

    @get:StringRes val about: Int
    val guide: Guide

    /** The sizes in dp that it is drawn for, the smallest first. */
    val sizes: List<SizeF>

    /** Tells that it has to be drawn again. */
    val changes: Flow<Any?>

    /** Reads what there is to show, and gives the drawing for each size. */
    suspend fun look(kit: WidgetKit): (SizeF) -> RemoteViews
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BoardModule {
    @Multibinds abstract fun boards(): Set<Board>
    @Binds @IntoSet abstract fun printer(board: PrinterBoard): Board
    @Binds @IntoSet abstract fun tools(board: ToolsBoard): Board
    @Binds @IntoSet abstract fun newest(board: NewestBoard): Board
    @Binds @IntoSet abstract fun center(center: WidgetCenter): OnWake
}

/** Keeps the widgets on the home screen up to date. Nothing is drawn while none of them is there. */
@Singleton
class WidgetCenter @Inject constructor(@ApplicationContext private val context: Context, private val boards: Set<@JvmSuppressWildcards Board>) : OnWake {
    private val manager = AppWidgetManager.getInstance(context)
    private val kit = WidgetKit(context)
    private val following = AtomicBoolean()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, cause -> Log.w("PrintNest", "A widget could not be drawn", cause) })

    override suspend fun wake() {
        boards.forEach { refresh(it) }
        follow()
    }

    @OptIn(FlowPreview::class)
    private fun follow() {
        if (!following.compareAndSet(false, true)) return
        boards.forEach { board -> scope.launch { board.changes.debounce(CALM_MS).collect { refresh(board) } } }
    }

    private suspend fun refresh(board: Board) {
        val ids = manager.getAppWidgetIds(ComponentName(context, board.provider))
        if (ids.isEmpty()) return
        val draw = board.look(kit)
        ids.forEach { put(it, board.sizes, draw) }
    }

    suspend fun refresh(provider: Class<*>) = boards.filter { it.provider == provider }.forEach { refresh(it) }

    /** Newer phones get the drawings for all sizes and choose by themselves. Older ones get the one that fits now. */
    private fun put(id: Int, sizes: List<SizeF>, draw: (SizeF) -> RemoteViews) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return manager.updateAppWidget(id, RemoteViews(sizes.associateWith(draw)))
        val room = manager.getAppWidgetOptions(id)
        val wide = room.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val high = room.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        manager.updateAppWidget(id, draw(sizes.filter { it.width <= wide + SLACK && it.height <= high + SLACK }.maxByOrNull { it.width * it.height } ?: sizes.first()))
    }

    private companion object {
        const val CALM_MS = 600L
        const val SLACK = 8
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDoor {
    fun widgets(): WidgetCenter
}

/** What Android calls when a widget is put on the home screen, or gets another size. */
abstract class BoardProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = draw(context)

    private fun draw(context: Context) {
        val center = EntryPointAccessors.fromApplication(context, WidgetDoor::class.java).widgets()
        val open = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(MOST_MS) { center.refresh(this@BoardProvider.javaClass) }
            } finally {
                // Android calls this directly in some cases, and then there is nothing to finish.
                open?.finish()
            }
        }
    }

    private companion object {
        const val MOST_MS = 8_000L
    }
}

class PrinterWidget : BoardProvider()
class ToolsWidget : BoardProvider()
class NewestWidget : BoardProvider()
