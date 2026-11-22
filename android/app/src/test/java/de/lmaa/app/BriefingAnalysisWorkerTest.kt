package de.lmaa.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `shouldUpdateForegroundStage allows transitions and skips duplicate consecutive stage`() {
        assertTrue(shouldUpdateForegroundStage(null, AnalysisStage.TRANSCRIPT))
        assertFalse(shouldUpdateForegroundStage(AnalysisStage.TRANSCRIPT, AnalysisStage.TRANSCRIPT))
        assertTrue(shouldUpdateForegroundStage(AnalysisStage.TRANSCRIPT, AnalysisStage.METADATA))
        assertTrue(shouldUpdateForegroundStage(AnalysisStage.METADATA, AnalysisStage.BRIEFING))
        assertTrue(shouldUpdateForegroundStage(AnalysisStage.BRIEFING, AnalysisStage.PERSISTING))
        assertFalse(shouldUpdateForegroundStage(AnalysisStage.PERSISTING, AnalysisStage.PERSISTING))
    }

    @Test
    fun `ForegroundStageDeduplicator emits initial TRANSCRIPT only once across worker lifecycle`() = runBlocking {
        val deduplicator = ForegroundStageDeduplicator()
        val emittedStages = mutableListOf<AnalysisStage>()

        assertTrue(deduplicator.updateIfChanged(AnalysisStage.TRANSCRIPT) { emittedStages += it })
        assertFalse(deduplicator.updateIfChanged(AnalysisStage.TRANSCRIPT) { emittedStages += it })
        assertTrue(deduplicator.updateIfChanged(AnalysisStage.METADATA) { emittedStages += it })
        assertTrue(deduplicator.updateIfChanged(AnalysisStage.BRIEFING) { emittedStages += it })
        assertTrue(deduplicator.updateIfChanged(AnalysisStage.PERSISTING) { emittedStages += it })

        assertEquals(
            listOf(
                AnalysisStage.TRANSCRIPT,
                AnalysisStage.METADATA,
                AnalysisStage.BRIEFING,
                AnalysisStage.PERSISTING,
            ),
            emittedStages,
        )
    }

    @Test
    fun `ForegroundStageDeduplicator does not record stage when update throws CancellationException`() = runBlocking {
        val deduplicator = ForegroundStageDeduplicator()
        val expected = CancellationException("cancelled")
        var caught: CancellationException? = null

        try {
            deduplicator.updateIfChanged(AnalysisStage.TRANSCRIPT) {
                throw expected
            }
        } catch (exception: CancellationException) {
            caught = exception
        }

        assertEquals(expected, caught)
        val emittedStages = mutableListOf<AnalysisStage>()
        assertTrue(deduplicator.updateIfChanged(AnalysisStage.TRANSCRIPT) { emittedStages += it })
        assertEquals(listOf(AnalysisStage.TRANSCRIPT), emittedStages)
    }
}
