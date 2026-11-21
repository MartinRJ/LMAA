package de.lmaa.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingAnalysisWorkerTest {
    @Test
    fun `runBestEffortForeground executes block cleanly on success`() = runBlocking {
        var invocations = 0

        runBestEffortForeground {
            invocations += 1
        }

        assertEquals(1, invocations)
    }

    @Test
    fun `runBestEffortForeground tolerates IllegalStateException and subclasses`() = runBlocking {
        class SimulatedForegroundNotAllowedException : IllegalStateException("background start denied")

        var attempted = false
        runBestEffortForeground {
            attempted = true
            throw SimulatedForegroundNotAllowedException()
        }

        assertTrue(attempted)
    }

    @Test
    fun `runBestEffortForeground rethrows CancellationException`() = runBlocking {
        val expected = CancellationException("worker cancelled")
        var caught: CancellationException? = null

        try {
            runBestEffortForeground {
                throw expected
            }
        } catch (exception: CancellationException) {
            caught = exception
        }

        assertEquals(expected, caught)
    }
}
