package de.lmaa.app.history

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AnalysisJobRepositoryTest {
    @Test
    fun consumeResultsChunksLargeListsIntoBatchesOfAtMost900() = runBlocking {
        val recordedChunks = mutableListOf<List<String>>()
        val recordedTimestamps = mutableListOf<Long>()
        val dao = RecordingConsumeDao(recordedChunks, recordedTimestamps)
        var now = 5_000L
        val repository = AnalysisJobRepository(dao) { ++now }
        val jobIds = List(1_900) { UUID.randomUUID() }

        val updated = repository.consumeResults(jobIds)

        assertEquals(1_900, updated)
        assertEquals(listOf(900, 900, 100), recordedChunks.map { it.size })
        assertEquals(jobIds.map(UUID::toString), recordedChunks.flatten())
        assertEquals(listOf(5_001L, 5_001L, 5_001L), recordedTimestamps)
    }

    private class RecordingConsumeDao(
        private val recordedChunks: MutableList<List<String>>,
        private val recordedTimestamps: MutableList<Long>,
    ) : AnalysisJobDao {
        override suspend fun keepInBackground(id: String, now: Long) = Unit
        override suspend fun pauseBeforeGeneration(id: String, now: Long): Int = 0
        override suspend fun insert(job: AnalysisJobEntity) = Unit
        override fun observeCurrent(): Flow<AnalysisJobEntity?> = emptyFlow()
        override fun observeActive(): Flow<List<AnalysisJobEntity>> = emptyFlow()
        override fun observeUnconsumedTerminal(): Flow<List<AnalysisJobEntity>> = emptyFlow()
        override suspend fun find(jobId: String): AnalysisJobEntity? = null
        override suspend fun findRecoverable(): List<AnalysisJobEntity> = emptyList()
        override suspend fun markRunning(jobId: String, stage: String, updatedAt: Long): Int = 0
        override suspend fun markEnqueuedIfRunning(jobId: String, updatedAt: Long): Int = 0
        override suspend fun markFailed(jobId: String, errorCode: String, updatedAt: Long): Int = 0
        override suspend fun cancel(jobId: String, updatedAt: Long): Int = 0
        override suspend fun consumeResult(jobId: String, consumedAt: Long): Int = 0
        override suspend fun consumeResults(jobIds: List<String>, consumedAt: Long): Int {
            recordedChunks += jobIds
            recordedTimestamps += consumedAt
            return jobIds.size
        }
    }
}
