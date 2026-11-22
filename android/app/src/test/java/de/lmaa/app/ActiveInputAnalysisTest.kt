package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveInputAnalysisTest {
    private val videoId = "dQw4w9WgXcQ"
    private val canonicalUrl = "https://www.youtube.com/watch?v=$videoId"
    private val otherCanonicalUrl = "https://www.youtube.com/watch?v=Rq5iOD-mcEI"

    private fun job(
        canonicalUrl: String = this.canonicalUrl,
        status: AnalysisJobStatus = AnalysisJobStatus.RUNNING,
        isBackground: Boolean = false,
    ): AnalysisJob = AnalysisJob(
        jobId = UUID.randomUUID(),
        canonicalUrl = canonicalUrl,
        status = status,
        stage = AnalysisStage.TRANSCRIPT,
        briefingId = null,
        errorCode = null,
        styleId = null,
        style = DEFAULT_BRIEFING_STYLE,
        isBackground = isBackground,
    )

    @Test
    fun `matches watch, youtu_be, shorts and share text for the same active videoId`() {
        val runningJob = listOf(job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.RUNNING))
        val enqueuedJob = listOf(job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.ENQUEUED))
        val backgroundJob = listOf(
            job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.RUNNING, isBackground = true),
        )

        assertTrue(hasActiveAnalysisForInput("https://www.youtube.com/watch?v=$videoId", runningJob))
        assertTrue(hasActiveAnalysisForInput("https://youtu.be/$videoId?si=abc123", runningJob))
        assertTrue(hasActiveAnalysisForInput("https://www.youtube.com/shorts/$videoId", enqueuedJob))
        assertTrue(hasActiveAnalysisForInput("Schau mal: https://m.youtube.com/watch?v=$videoId!", backgroundJob))
    }

    @Test
    fun `returns false for a different video or empty active job list`() {
        val activeJobs = listOf(job(canonicalUrl = otherCanonicalUrl, status = AnalysisJobStatus.RUNNING))

        assertFalse(hasActiveAnalysisForInput(canonicalUrl, activeJobs))
        assertFalse(hasActiveAnalysisForInput(canonicalUrl, emptyList()))
    }

    @Test
    fun `returns false for blank, invalid or ambiguous input`() {
        val activeJobs = listOf(job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.RUNNING))

        assertFalse(hasActiveAnalysisForInput("", activeJobs))
        assertFalse(hasActiveAnalysisForInput("   ", activeJobs))
        assertFalse(hasActiveAnalysisForInput("https://example.com/watch?v=$videoId", activeJobs))
        assertFalse(hasActiveAnalysisForInput("kein link", activeJobs))
        assertFalse(hasActiveAnalysisForInput("$canonicalUrl $otherCanonicalUrl", activeJobs))
    }

    @Test
    fun `returns false when matching jobs are no longer active`() {
        val terminalJobs = listOf(
            job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.SUCCEEDED),
            job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.FAILED),
            job(canonicalUrl = canonicalUrl, status = AnalysisJobStatus.CANCELLED),
        )

        assertFalse(hasActiveAnalysisForInput(canonicalUrl, terminalJobs))
        assertFalse(hasActiveAnalysisForInput("https://youtu.be/$videoId", terminalJobs))
    }
}
