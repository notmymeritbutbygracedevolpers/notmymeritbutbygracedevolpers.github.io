package app.printnest.core.ui

import android.util.Log
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintException
import app.printnest.core.model.asFileError
import app.printnest.core.model.asPrintError
import app.printnest.core.model.shielded
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** Work of a page. Whatever goes wrong in it comes out as a [PrintException], so the page can say it, take its busy sign away and go on. */
inline fun <T> explained(block: () -> T): T = shielded({ PrintException(it.asPrintError(), it) }, block)

/** Does the work of a page and gives what went wrong, or null when nothing did. A page that was left meanwhile hears nothing, because then this ends without an answer. */
suspend fun troubleOf(block: suspend () -> Unit): PrintError? = try {
    explained { block() }
    null
} catch (e: PrintException) {
    e.error
} catch (e: IOException) {
    e.asFileError()
} catch (_: OutOfMemoryError) {
    PrintError.NotEnoughMemory
}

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

    /** Finishes something small although its page is closed already, such as saving the last change. */
    fun finish(work: suspend () -> Unit) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { guard(work) }
    }

    /** Runs what a button starts. The answer is null when it did not work, and the reason is on the screen then. */
    suspend fun <T> guard(block: suspend () -> T): T? = try {
        explained { block() }
    } catch (e: PrintException) {
        report(e)
        null
    } catch (e: IOException) {
        report(e)
        null
    }
}
