package app.printnest.core.ui

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnsTest {
    private val done = mutableListOf<String>()
    private val busy = mutableListOf<Boolean>()

    private suspend fun settled() {
        while (busy.lastOrNull() != false) delay(2)
    }

    /** Pictures of a second paper were chosen while those of the first one were still being saved. They were thrown away. */
    @Test
    fun whatIsAskedForMeanwhileWaitsForItsTurn() = runBlocking {
        val turns = Turns(this) { busy += it }
        for (name in listOf("RC book", "Aadhaar", "PAN")) turns.add {
            done += "$name begins"
            delay(10)
            done += "$name is saved"
        }
        settled()
        assertEquals(listOf("RC book begins", "RC book is saved", "Aadhaar begins", "Aadhaar is saved", "PAN begins", "PAN is saved"), done)
        assertEquals("busy until the last one is done", listOf(true, true, true, true, true, false), busy)
    }

    @Test
    fun aSecondTapOnTheSameButtonCountsOnce() = runBlocking {
        val turns = Turns(this) { busy += it }
        repeat(3) { turns.add("print") { delay(5); done += "printed" } }
        turns.add("open") { done += "opened" }
        settled()
        assertEquals(listOf("printed", "opened"), done)
        turns.add("print") { done += "printed again" }
        settled()
        assertEquals("later it can be done again", listOf("printed", "opened", "printed again"), done)
    }

    @Test
    fun whatFailsDoesNotHoldUpTheOthers() = runBlocking {
        val said = mutableListOf<String?>()
        val turns = Turns(CoroutineScope(coroutineContext + SupervisorJob() + CoroutineExceptionHandler { _, e -> said += e.message })) { busy += it }
        turns.add("print") { yield(); error("no paper") }
        turns.add { done += "saved" }
        settled()
        assertEquals(listOf("saved"), done)
        assertEquals(listOf<String?>("no paper"), said)
        turns.add("print") { done += "printed" }
        settled()
        assertTrue("the name is free again", "printed" in done)
    }
}
