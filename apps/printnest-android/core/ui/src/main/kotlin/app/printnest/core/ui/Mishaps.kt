package app.printnest.core.ui

import android.util.Log
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asPrintError
import app.printnest.core.model.shielded
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

/**
 * What no page has expected. The app says it and stays open, instead of closing in the middle of somebody's work.
 * Everything that a page can foresee is still caught and explained by the page itself.
 */
object Mishaps {
    private val _last = MutableStateFlow<PrintError?>(null)

    /** Shown above every page until it is read. */
    val last: StateFlow<PrintError?> = _last.asStateFlow()

    fun report(cause: Throwable) {
        Log.w("PrintNest", "Nobody expected this", cause)
        _last.value = cause.asPrintError()
    }

    fun seen() {
        _last.value = null
    }

    /** Where a page does its work. It ends together with the page. */
    fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, cause -> report(cause) })

    /** Runs what a button starts. The answer is null when it did not work, and the reason is on the screen then. */
    suspend fun <T> guard(block: suspend () -> T): T? = try {
        shielded({ PrintException(it.asPrintError(), it) }) { block() }
    } catch (e: PrintException) {
        report(e)
        null
    } catch (e: IOException) {
        report(e)
        null
    }
}
