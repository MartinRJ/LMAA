package de.lmaa.app

import de.lmaa.app.history.AnalysisJobDao
import de.lmaa.app.history.AnalysisJobEntity
import de.lmaa.app.history.AnalysisJobRepository
import de.lmaa.app.history.AnalysisJobStatus
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalysisWorkSchedulerTest {
    @Test
    fun `enqueue delegates to enqueueUniqueKeep with per-job uniqueName`() = runBlocking {
        val enqueuer = FakeAnalysisWorkEnqueuer()
        val scheduler = AnalysisWorkScheduler(enqueuer)
        val jobId = UUID.randomUUID()

        scheduler.enqueue(jobId)
        scheduler.enqueue(jobId)

        val expectedName = AnalysisWorkScheduler.uniqueName(jobId)
        assertEquals("lmaa-analysis-$jobId", expectedName)
        assertEquals(
            listOf(expectedName to jobId, expectedName to jobId),
            enqueuer.enqueued,
        )
        assertEquals(emptyList<String>(), enqueuer.cancelled)
    }

    @Test
    fun `reconcile enqueues ENQUEUED and RUNNING jobs and skips job cancelled mid-loop`() = runBlocking {
        val dao = FakeAnalysisJobDao()
        var now = 1_000L
        val repository = AnalysisJobRepository(dao) { ++now }
        val jobA = repository.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        val jobB = repository.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")
        val jobC = repository.create("https://www.youtube.com/watch?v=ABCDEFGHIJK")
        val jobD = repository.create("https://www.youtube.com/watch?v=LMNOPQRSTUV")
        repository.markRunning(jobC.jobId, AnalysisStage.BRIEFING)
        repository.markFailed(jobD.jobId, "SYNTHETIC_ERROR")

        // Simulate jobA being cancelled between findRecoverable() and the per-item find() re-check.
        dao.onFind = { requestedId ->
            if (requestedId == jobA.jobId.toString()) {
                dao.cancel(jobA.jobId.toString(), ++now)
            }
        }

        val enqueuer = FakeAnalysisWorkEnqueuer()
        val scheduler = AnalysisWorkScheduler(enqueuer)

        scheduler.reconcile(repository)

        assertEquals(
            listOf(
                AnalysisWorkScheduler.uniqueName(jobB.jobId) to jobB.jobId,
                AnalysisWorkScheduler.uniqueName(jobC.jobId) to jobC.jobId,
            ),
            enqueuer.enqueued,
        )
    }

    @Test
    fun `cancel updates repository and cancels only target uniqueName`() = runBlocking {
        val dao = FakeAnalysisJobDao()
        var now = 1_000L
        val repository = AnalysisJobRepository(dao) { ++now }
        val jobA = repository.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        val jobB = repository.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")

        val enqueuer = FakeAnalysisWorkEnqueuer()
        val scheduler = AnalysisWorkScheduler(enqueuer)

        scheduler.cancel(repository, jobA.jobId)

        assertEquals(AnalysisJobStatus.CANCELLED, repository.find(jobA.jobId)?.status)
        assertEquals(AnalysisJobStatus.ENQUEUED, repository.find(jobB.jobId)?.status)
        assertEquals(listOf(AnalysisWorkScheduler.uniqueName(jobA.jobId)), enqueuer.cancelled)
    }

    private class FakeAnalysisWorkEnqueuer : AnalysisWorkEnqueuer {
        val enqueued = mutableListOf<Pair<String, UUID>>()
        val cancelled = mutableListOf<String>()

        override suspend fun enqueueUniqueKeep(uniqueName: String, jobId: UUID) {
            enqueued += uniqueName to jobId
        }

        override suspend fun cancelUnique(uniqueName: String) {
            cancelled += uniqueName
        }
    }

    private class FakeAnalysisJobDao : AnalysisJobDao {
        private val jobs = linkedMapOf<String, AnalysisJobEntity>()
        private val snapshot = MutableStateFlow<List<AnalysisJobEntity>>(emptyList())
        var onFind: (suspend (String) -> Unit)? = null

        private fun publish() {
            snapshot.value = jobs.values.toList()
        }

        override suspend fun keepInBackground(id: String, now: Long) {
            jobs[id]?.let {
                jobs[id] = it.copy(resultConsumedAtEpochMillis = now)
                publish()
            }
        }

        override suspend fun pauseBeforeGeneration(id: String, now: Long): Int {
            val current = jobs[id] ?: return 0
            if (current.status !in setOf("ENQUEUED", "RUNNING")) return 0
            if (current.stage !in setOf("TRANSCRIPT", "METADATA")) return 0
            jobs[id] = current.copy(
                status = "CANCELLED",
                resultConsumedAtEpochMillis = now,
                updatedAtEpochMillis = now,
            )
            publish()
            return 1
        }

        override suspend fun insert(job: AnalysisJobEntity) {
            jobs[job.jobId] = job
            publish()
        }

        override fun observeCurrent(): Flow<AnalysisJobEntity?> = snapshot.map { list ->
            list.filter { it.status in setOf("ENQUEUED", "RUNNING") || it.resultConsumedAtEpochMillis == null }
                .maxByOrNull { it.createdAtEpochMillis }
        }

        override fun observeActive(): Flow<List<AnalysisJobEntity>> = snapshot.map { list ->
            list.filter { it.status in setOf("ENQUEUED", "RUNNING") }
                .sortedWith(compareBy<AnalysisJobEntity> { it.createdAtEpochMillis }.thenBy { it.jobId })
        }

        override fun observeUnconsumedTerminal(): Flow<List<AnalysisJobEntity>> = snapshot.map { list ->
            list.filter { it.status in setOf("SUCCEEDED", "FAILED") && it.resultConsumedAtEpochMillis == null }
                .sortedWith(compareBy<AnalysisJobEntity> { it.updatedAtEpochMillis }.thenBy { it.jobId })
        }

        override suspend fun find(jobId: String): AnalysisJobEntity? {
            onFind?.invoke(jobId)
            return jobs[jobId]
        }

        override suspend fun findRecoverable(): List<AnalysisJobEntity> = jobs.values
            .filter { it.status in setOf("ENQUEUED", "RUNNING") }
            .sortedBy { it.createdAtEpochMillis }

        override suspend fun markRunning(jobId: String, stage: String, updatedAt: Long): Int {
            val current = jobs[jobId] ?: return 0
            if (current.status !in setOf("ENQUEUED", "RUNNING")) return 0
            jobs[jobId] = current.copy(status = "RUNNING", stage = stage, updatedAtEpochMillis = updatedAt)
            publish()
            return 1
        }

        override suspend fun markEnqueuedIfRunning(jobId: String, updatedAt: Long): Int {
            val current = jobs[jobId] ?: return 0
            if (current.status != "RUNNING") return 0
            jobs[jobId] = current.copy(status = "ENQUEUED", updatedAtEpochMillis = updatedAt)
            publish()
            return 1
        }

        override suspend fun markFailed(jobId: String, errorCode: String, updatedAt: Long): Int {
            val current = jobs[jobId] ?: return 0
            if (current.status !in setOf("ENQUEUED", "RUNNING")) return 0
            jobs[jobId] = current.copy(
                status = "FAILED",
                errorCode = errorCode,
                resultConsumedAtEpochMillis = null,
                updatedAtEpochMillis = updatedAt,
            )
            publish()
            return 1
        }

        override suspend fun cancel(jobId: String, updatedAt: Long): Int {
            val current = jobs[jobId] ?: return 0
            if (current.status !in setOf("ENQUEUED", "RUNNING")) return 0
            jobs[jobId] = current.copy(
                status = "CANCELLED",
                resultConsumedAtEpochMillis = updatedAt,
                updatedAtEpochMillis = updatedAt,
            )
            publish()
            return 1
        }

        override suspend fun consumeResult(jobId: String, consumedAt: Long): Int {
            val current = jobs[jobId] ?: return 0
            if (current.status !in setOf("SUCCEEDED", "FAILED", "CANCELLED")) return 0
            if (current.resultConsumedAtEpochMillis != null) return 0
            jobs[jobId] = current.copy(
                resultConsumedAtEpochMillis = consumedAt,
                updatedAtEpochMillis = consumedAt,
            )
            publish()
            return 1
        }

        override suspend fun consumeResults(jobIds: List<String>, consumedAt: Long): Int {
            var count = 0
            jobIds.forEach { id ->
                count += consumeResult(id, consumedAt)
            }
            return count
        }
    }
}
