package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID

internal object AnalysisFocusPolicy {
    fun jobsToPauseForFocus(
        activeJobs: List<AnalysisJob>,
        targetJobId: UUID?,
        focusCanonicalUrl: String?,
    ): List<AnalysisJob> {
        val candidates = activeJobs.filter { job ->
            (job.status == AnalysisJobStatus.ENQUEUED || job.status == AnalysisJobStatus.RUNNING) &&
                !job.isBackground
        }
        if (targetJobId != null) {
            return candidates.filter { it.jobId == targetJobId }
        }
        if (focusCanonicalUrl.isNullOrBlank()) return emptyList()
        return candidates.filter { it.canonicalUrl == focusCanonicalUrl }
    }

    fun shouldSkipRacingNormalStart(
        focused: Boolean,
        question: String,
        candidateCanonicalUrl: String,
        focusCanonicalUrl: String?,
    ): Boolean = focused &&
        question.isBlank() &&
        !focusCanonicalUrl.isNullOrBlank() &&
        candidateCanonicalUrl == focusCanonicalUrl
}
