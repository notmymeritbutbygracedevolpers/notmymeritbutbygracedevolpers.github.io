package app.printnest.core.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The work of a page, one thing after the other. What a quick finger asks for in the meantime waits for its turn, so nothing
 * is lost. Only a thing with a name, such as opening a preview, is left out while the same is still being done, because nobody
 * wants it twice. It belongs to one page and is only touched from the thread that draws it.
 */
class Turns(private val scope: CoroutineScope, private val onBusy: (Boolean) -> Unit) {
    private val turn = Mutex()
    private val named = mutableSetOf<String>()
    private var waiting = 0

    /** [work] says by itself what goes wrong in it. */
    fun add(name: String = "", work: suspend () -> Unit) {
        if (name.isNotEmpty() && !named.add(name)) return
        waiting++
        onBusy(true)
        scope.launch {
            try {
                turn.withLock { work() }
            } finally {
                named.remove(name)
                onBusy(--waiting > 0)
            }
        }
    }
}
