package app.printnest.print.service

import app.printnest.core.model.JobState
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintSettings
import app.printnest.core.policy.Cover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the page of a print run says while papers come out, fail, are stopped, or are deleted from the queue. */
class RunStateTest {
    private val cover = RunCover("doc", Cover.EMPTY)
    private fun job(id: Long, state: JobState) = PrintJob(id, "Policy", "p", "Printer", "/x.pdf", 2, PrintSettings(), state)
    private fun run(covers: Int, vararg jobs: Pair<Long, JobState>, coverJobs: List<Long> = emptyList(), out: Set<Long> = emptySet(), all: List<Long> = listOf(1, 2)) =
        RunState(PrintRun("Policy", "doc", "p", all, List(covers) { cover }, coverJobs, out), jobs.map { job(it.first, it.second) })

    @Test fun theCoverWaitsUntilAllPapersAreOut() {
        assertNull(run(1, 1L to JobState.SENT, 2L to JobState.SENDING).nextCover)
        val ready = run(1, 1L to JobState.SENT, 2L to JobState.PRINTED)
        assertEquals(cover, ready.nextCover)
        assertFalse(ready.finished)
        assertFalse("the cover is on its way", run(1, 1L to JobState.SENT, 2L to JobState.SENT, 3L to JobState.SENDING, coverJobs = listOf(3)).finished)
        assertTrue(run(1, 1L to JobState.SENT, 2L to JobState.SENT, 3L to JobState.SENT, coverJobs = listOf(3)).finished)
    }

    @Test fun aClearedQueueDoesNotLeaveTheRunBehind() {
        assertEquals("the cover still has its turn", cover, run(1).nextCover)
        assertTrue(run(0).finished)
        assertFalse("it was printed, not stopped", run(0).stopped)
    }

    @Test fun whoeverStopsEverythingIsNotAskedForTheCover() {
        val stopped = run(1, 1L to JobState.CANCELLED, 2L to JobState.CANCELLED)
        assertTrue(stopped.stopped && stopped.finished)
        assertNull(stopped.nextCover)
        val half = run(1, 1L to JobState.SENT, 2L to JobState.CANCELLED)
        assertFalse(half.stopped)
        assertTrue(half.partly)
        assertEquals(cover, half.nextCover)
    }

    @Test fun aFailedJobStopsTheRunUntilItIsLeftOut() {
        val failed = run(1, 1L to JobState.SENT, 2L to JobState.FAILED)
        assertEquals(2L, failed.failed?.id)
        assertNull(failed.nextCover)
        assertFalse(failed.finished)
        val without = run(1, 1L to JobState.SENT, 2L to JobState.FAILED, out = setOf(2))
        assertNull(without.failed)
        assertEquals(cover, without.nextCover)
        val nothing = run(1, 1L to JobState.FAILED, out = setOf(1), all = listOf(1))
        assertTrue(nothing.stopped && nothing.finished)
        val coverFailed = run(1, 1L to JobState.SENT, 2L to JobState.SENT, 3L to JobState.FAILED, coverJobs = listOf(3), out = setOf(3))
        assertTrue(coverFailed.finished && coverFailed.partly && !coverFailed.stopped)
    }
}
