package de.lmaa.app

import de.lmaa.app.history.AnalysisJob
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID

internal data class AutoOpenContext(
    val isOnHome: Boolean,
    val hasOpenDetail: Boolean,
    val hasModalDialog: Boolean,
    val hasPendingShares: Boolean,
)

internal sealed interface AutoOpenDecision {
    data object None : AutoOpenDecision
    data class OpenBriefing(val jobId: UUID, val briefingId: Long) : AutoOpenDecision
    data class KeepInHistory(val jobIds: List<UUID>) : AutoOpenDecision
}

internal object AnalysisAutoOpenPolicy {
    fun decide(
        unconsumedTerminal: List<AnalysisJob>,
        context: AutoOpenContext,
    ): AutoOpenDecision {
        val succeeded = unconsumedTerminal.filter { it.status == AnalysisJobStatus.SUCCEEDED }
        if (succeeded.isEmpty()) return AutoOpenDecision.None

        val canAutoOpenSingle = succeeded.size == 1 &&
            context.isOnHome &&
            !context.hasOpenDetail &&
            !context.hasModalDialog &&
            !context.hasPendingShares

        if (canAutoOpenSingle) {
            val job = succeeded.single()
            val briefingId = job.briefingId
            if (briefingId != null && !job.isBackground) {
                return AutoOpenDecision.OpenBriefing(jobId = job.jobId, briefingId = briefingId)
            }
        }
        return AutoOpenDecision.KeepInHistory(jobIds = succeeded.map { it.jobId })
    }
}
