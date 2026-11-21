package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalysisAutoOpenPolicyTest {
    private val freeHome = AutoOpenContext(
        isOnHome = true,
        hasOpenDetail = false,
        hasModalDialog = false,
        hasPendingShares = false,
    )

    private fun job(
        status: AnalysisJobStatus,
        briefingId: Long? = null,
        errorCode: String? = null,
        isBackground: Boolean = false,
    ): AnalysisJob = AnalysisJob(
        jobId = UUID.randomUUID(),
        canonicalUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        status = status,
        stage = AnalysisStage.PERSISTING,
        briefingId = briefingId,
        errorCode = errorCode,
        styleId = null,
        style = DEFAULT_BRIEFING_STYLE,
        isBackground = isBackground,
    )

    @Test
    fun `empty or failed-only list returns None`() {
        assertEquals(
            AutoOpenDecision.None,
            AnalysisAutoOpenPolicy.decide(emptyList(), freeHome),
        )
        val failedJob = job(status = AnalysisJobStatus.FAILED, errorCode = "TRANSCRIPTS_DISABLED")
        assertEquals(
            AutoOpenDecision.None,
            AnalysisAutoOpenPolicy.decide(listOf(failedJob), freeHome),
        )
    }

    @Test
    fun `single succeeded job on free home opens briefing`() {
        val succeededA = job(status = AnalysisJobStatus.SUCCEEDED, briefingId = 10L)

        assertEquals(
            AutoOpenDecision.OpenBriefing(jobId = succeededA.jobId, briefingId = 10L),
            AnalysisAutoOpenPolicy.decide(listOf(succeededA), freeHome),
        )
    }

    @Test
    fun `single succeeded job with failed sibling on free home still opens succeeded briefing`() {
        val succeededA = job(status = AnalysisJobStatus.SUCCEEDED, briefingId = 10L)
        val failedX = job(status = AnalysisJobStatus.FAILED, errorCode = "OPENAI_HTTP_429")

        assertEquals(
            AutoOpenDecision.OpenBriefing(jobId = succeededA.jobId, briefingId = 10L),
            AnalysisAutoOpenPolicy.decide(listOf(succeededA, failedX), freeHome),
        )
    }

    @Test
    fun `single succeeded job keeps in history when detail or other screen or modal or pending shares active`() {
        val succeededA = job(status = AnalysisJobStatus.SUCCEEDED, briefingId = 10L)
        val expected = AutoOpenDecision.KeepInHistory(listOf(succeededA.jobId))

        assertEquals(
            expected,
            AnalysisAutoOpenPolicy.decide(listOf(succeededA), freeHome.copy(hasOpenDetail = true)),
        )
        assertEquals(
            expected,
            AnalysisAutoOpenPolicy.decide(listOf(succeededA), freeHome.copy(isOnHome = false)),
        )
        assertEquals(
            expected,
            AnalysisAutoOpenPolicy.decide(listOf(succeededA), freeHome.copy(hasModalDialog = true)),
        )
        assertEquals(
            expected,
            AnalysisAutoOpenPolicy.decide(listOf(succeededA), freeHome.copy(hasPendingShares = true)),
        )
    }

    @Test
    fun `single background or null-briefing succeeded job keeps in history`() {
        val backgroundJob = job(
            status = AnalysisJobStatus.SUCCEEDED,
            briefingId = 10L,
            isBackground = true,
        )
        assertEquals(
            AutoOpenDecision.KeepInHistory(listOf(backgroundJob.jobId)),
            AnalysisAutoOpenPolicy.decide(listOf(backgroundJob), freeHome),
        )

        val nullBriefingJob = job(status = AnalysisJobStatus.SUCCEEDED, briefingId = null)
        assertEquals(
            AutoOpenDecision.KeepInHistory(listOf(nullBriefingJob.jobId)),
            AnalysisAutoOpenPolicy.decide(listOf(nullBriefingJob), freeHome),
        )
    }

    @Test
    fun `multiple succeeded jobs keep all in history and ignore failed siblings`() {
        val succeededA = job(status = AnalysisJobStatus.SUCCEEDED, briefingId = 10L)
        val failedX = job(status = AnalysisJobStatus.FAILED, errorCode = "TRANSCRIPTS_DISABLED")
        val succeededB = job(status = AnalysisJobStatus.SUCCEEDED, briefingId = 20L)

        assertEquals(
            AutoOpenDecision.KeepInHistory(listOf(succeededA.jobId, succeededB.jobId)),
            AnalysisAutoOpenPolicy.decide(listOf(succeededA, failedX, succeededB), freeHome),
        )
    }
}
