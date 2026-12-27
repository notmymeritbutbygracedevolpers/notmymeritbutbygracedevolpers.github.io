package app.printnest

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.ui.Mishaps
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** An error that nobody has foreseen is said in words. Before, Android closed the whole app. */
@RunWith(AndroidJUnit4::class)
class MishapTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "mishap") }

    @Test
    fun aPageThatFailsDoesNotCloseTheApp() = walk.follow("page") {
        walk.start()
        Mishaps.scope().launch { throw IllegalStateException("made for this test") }
        walk.wait("Something went wrong")
        walk.shot("said")
        walk.tap("OK")
        app.waitUntil(10_000) { !walk.shows("Something went wrong") }
        walk.wait(HOME)
        walk.tap("Printers")
        walk.wait("Printers")
    }

    @Test
    fun aButtonThatFailsSaysWhy() = walk.follow("button") {
        walk.start()
        val answer = runBlocking { Mishaps.guard<String> { throw IOException("write failed: ENOSPC") } }
        assertNull(answer)
        walk.wait("The phone is full")
        walk.tap("OK")
        assertEquals("fine", runBlocking { Mishaps.guard { "fine" } })
        assertNull(Mishaps.last.value)
    }
}
