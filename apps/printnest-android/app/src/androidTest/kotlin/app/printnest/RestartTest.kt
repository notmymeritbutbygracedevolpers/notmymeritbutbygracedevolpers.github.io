package app.printnest

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.model.ConnectionType
import app.printnest.core.model.DirectCapabilities
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.PrinterEndpoint
import app.printnest.core.model.Quality
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Two halves of one check: the app is killed while a job is being sent, and has to explain that when it starts again. */
@RunWith(AndroidJUnit4::class)
class RestartTest {
    @Test
    fun startsAJobThatNeverEnds() = runBlocking<Unit> {
        val slow = Support.printer("Slow", PrinterEndpoint(ConnectionType.RAW_9100, HOST, 9106), DirectCapabilities.of(PageLanguage.PCL, "Slow", color = true, hostBased = null))
        val document = Support.open("hundred.pdf")
        val id = Support.hooks.manager().submit(TITLE, slow, Support.hooks.documents().pdf(document.id), document.pageCount, PrintSettings(quality = Quality.HIGH))
        withTimeout(60_000) { Support.hooks.jobs().watch(id).first { it?.state?.name == "SENDING" } }
        // The process ends together with this test, in the middle of the job.
    }

    @Test
    fun theInterruptedJobIsExplained() = runBlocking<Unit> {
        val job = withTimeout(30_000) { Support.hooks.jobs().jobs.first { list -> list.any { it.title == TITLE && it.state.finished } } }.first { it.title == TITLE }
        assertTrue("${job.state} ${job.errorTitle}", job.state.name == "FAILED" && job.errorNextStep.isNotBlank())
    }

    private companion object {
        const val TITLE = "Interrupted"
    }
}
