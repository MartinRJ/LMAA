package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisFocusPolicyTest {
    private val url1 = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    private val url2 = "https://www.youtube.com/watch?v=Rq5iOD-mcEI"

    private fun job(
        canonicalUrl: String,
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
    fun `targetJobId selects only that specific non-background active job`() {
        val jobA = job(url1, status = AnalysisJobStatus.RUNNING)
        val jobB = job(url1, status = AnalysisJobStatus.ENQUEUED)
        val backgroundA = job(url1, status = AnalysisJobStatus.RUNNING, isBackground = true)
        val completed = job(url1, status = AnalysisJobStatus.SUCCEEDED)

        assertEquals(
            listOf(jobA),
            AnalysisFocusPolicy.jobsToPauseForFocus(
                activeJobs = listOf(jobA, jobB, completed),
                targetJobId = jobA.jobId,
                focusCanonicalUrl = url1,
            ),
        )
        assertEquals(
            emptyList<AnalysisJob>(),
            AnalysisFocusPolicy.jobsToPauseForFocus(
                activeJobs = listOf(backgroundA, jobB),
                targetJobId = backgroundA.jobId,
                focusCanonicalUrl = url1,
            ),
        )
        assertEquals(
            emptyList<AnalysisJob>(),
            AnalysisFocusPolicy.jobsToPauseForFocus(
                activeJobs = listOf(jobA, jobB, completed),
                targetJobId = completed.jobId,
                focusCanonicalUrl = url1,
            ),
        )
        assertEquals(
            listOf(jobB),
            AnalysisFocusPolicy.jobsToPauseForFocus(
                activeJobs = listOf(completed, jobB),
                targetJobId = null,
                focusCanonicalUrl = url1,
            ),
        )
    }

    @Test
    fun `focusCanonicalUrl selects only matching URL and leaves other videos untouched`() {
        val jobA = job(url1, status = AnalysisJobStatus.RUNNING)
        val jobB = job(url2, status = AnalysisJobStatus.ENQUEUED)
        val backgroundA = job(url1, status = AnalysisJobStatus.RUNNING, isBackground = true)

        assertEquals(
            listOf(jobA),
            AnalysisFocusPolicy.jobsToPauseForFocus(
                activeJobs = listOf(jobA, jobB, backgroundA),
                targetJobId = null,
                focusCanonicalUrl = url1,
            ),
        )
        assertEquals(
            emptyList<AnalysisJob>(),
            AnalysisFocusPolicy.jobsToPauseForFocus(
                activeJobs = listOf(jobA, jobB),
                targetJobId = null,
                focusCanonicalUrl = "   ",
            ),
        )
    }

    @Test
    fun `shouldSkipRacingNormalStart skips only same URL with blank question while focused`() {
        assertTrue(
            AnalysisFocusPolicy.shouldSkipRacingNormalStart(
                focused = true,
                question = "   ",
                candidateCanonicalUrl = url1,
                focusCanonicalUrl = url1,
            ),
        )
        assertFalse(
            AnalysisFocusPolicy.shouldSkipRacingNormalStart(
                focused = true,
                question = "",
                candidateCanonicalUrl = url2,
                focusCanonicalUrl = url1,
            ),
        )
        assertFalse(
            AnalysisFocusPolicy.shouldSkipRacingNormalStart(
                focused = true,
                question = "Fokus auf Architektur",
                candidateCanonicalUrl = url1,
                focusCanonicalUrl = url1,
            ),
        )
        assertFalse(
            AnalysisFocusPolicy.shouldSkipRacingNormalStart(
                focused = false,
                question = "",
                candidateCanonicalUrl = url1,
                focusCanonicalUrl = url1,
            ),
        )
        assertFalse(
            AnalysisFocusPolicy.shouldSkipRacingNormalStart(
                focused = true,
                question = "",
                candidateCanonicalUrl = url1,
                focusCanonicalUrl = null,
            ),
        )
    }
}
