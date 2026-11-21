package de.lmaa.app.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.lmaa.app.AnalysisStage
import de.lmaa.app.BriefingDocument
import de.lmaa.app.BriefingStyleSnapshot
import de.lmaa.app.CompletedAnalysis
import de.lmaa.app.OpenAiResponsesClient
import de.lmaa.app.TranscriptDocument
import de.lmaa.app.TranscriptSegment
import de.lmaa.app.VideoMetadata
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnalysisJobRepositoryInstrumentedTest {
    private lateinit var context: Context
    private val databaseName = "lmaa-analysis-job-instrumented-test.db"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(databaseName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun runningJob_survivesDatabaseReopen_andTerminalResultCanBeConsumed() = runBlocking {
        var database = openDatabase()
        var repository = AnalysisJobRepository(database.analysisJobDao())
        val style = BriefingStyleSnapshot("Code", "Fokus auf Implementierung", "Deutsch")
        val created = repository.create(
            canonicalUrl = "https://www.youtube.com/watch?v=Rq5iOD-mcEI",
            style = style,
            styleId = 42L,
        )

        repository.markRunning(created.jobId, AnalysisStage.BRIEFING)
        assertEquals(AnalysisJobStatus.RUNNING, repository.current.first()?.status)
        assertEquals(AnalysisStage.BRIEFING, repository.current.first()?.stage)

        database.close()
        database = openDatabase()
        repository = AnalysisJobRepository(database.analysisJobDao())

        val recovered = repository.findRecoverable().single()
        assertEquals(created.jobId, recovered.jobId)
        assertEquals(42L, recovered.styleId)
        assertEquals(style, recovered.style)
        repository.markFailed(created.jobId, "SYNTHETIC_ERROR")
        assertEquals("SYNTHETIC_ERROR", repository.current.first()?.errorCode)
        repository.consumeResult(created.jobId)
        assertNull(repository.current.first())
        database.close()
    }

    @Test
    fun parallelActiveJobs_areObservedInFifoOrder_andCompletedJobMovesToUnconsumedTerminal() = runBlocking {
        val database = openDatabase()
        try {
            var now = 1_000L
            val jobs = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val history = BriefingHistoryRepository(database.briefingDao())
            val jobA = jobs.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")
            val jobB = jobs.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

            assertEquals(listOf(jobA.jobId, jobB.jobId), jobs.active.first().map { it.jobId })
            assertTrue(jobs.unconsumedTerminal.first().isEmpty())

            history.saveForJob(jobA.jobId, analysis("Rq5iOD-mcEI", "Briefing A"))

            assertEquals(listOf(jobB.jobId), jobs.active.first().map { it.jobId })
            assertEquals(listOf(jobA.jobId), jobs.unconsumedTerminal.first().map { it.jobId })
        } finally {
            database.close()
        }
    }

    @Test
    fun consumeResult_andConsumeResults_areAtomicAndIdempotent() = runBlocking {
        val database = openDatabase()
        try {
            var now = 1_000L
            val jobs = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val history = BriefingHistoryRepository(database.briefingDao())
            val jobA = jobs.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")
            val jobB = jobs.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            val jobC = jobs.create("https://www.youtube.com/watch?v=ABCDEFGHIJK")

            assertFalse(jobs.consumeResult(jobA.jobId))
            history.saveForJob(jobA.jobId, analysis("Rq5iOD-mcEI", "Briefing A"))
            assertTrue(jobs.consumeResult(jobA.jobId))
            assertFalse(jobs.consumeResult(jobA.jobId))
            assertEquals(0, jobs.consumeResults(emptyList()))

            history.saveForJob(jobB.jobId, analysis("dQw4w9WgXcQ", "Briefing B"))
            history.saveForJob(jobC.jobId, analysis("ABCDEFGHIJK", "Briefing C"))
            assertEquals(listOf(jobB.jobId, jobC.jobId), jobs.unconsumedTerminal.first().map { it.jobId })

            assertEquals(2, jobs.consumeResults(listOf(jobB.jobId, jobC.jobId)))
            assertEquals(0, jobs.consumeResults(listOf(jobB.jobId, jobC.jobId)))
            assertTrue(jobs.unconsumedTerminal.first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun failedParallelJob_remainsVisibleWithoutAffectingActiveSibling() = runBlocking {
        val database = openDatabase()
        try {
            var now = 1_000L
            val jobs = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val jobA = jobs.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")
            val jobB = jobs.create("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            jobs.markRunning(jobB.jobId, AnalysisStage.BRIEFING)

            jobs.markFailed(jobA.jobId, "TRANSCRIPTS_DISABLED")

            assertEquals(listOf(jobB.jobId), jobs.active.first().map { it.jobId })
            assertEquals(listOf(jobA.jobId), jobs.unconsumedTerminal.first().map { it.jobId })

            assertTrue(jobs.consumeResult(jobA.jobId))
            assertTrue(jobs.unconsumedTerminal.first().isEmpty())
            assertEquals(listOf(jobB.jobId), jobs.active.first().map { it.jobId })
        } finally {
            database.close()
        }
    }

    @Test
    fun backgroundFocusedJob_completesIntoHistoryWithoutEnteringUnconsumedTerminal() = runBlocking {
        val database = openDatabase()
        try {
            var now = 1_000L
            val jobs = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val history = BriefingHistoryRepository(database.briefingDao())
            val jobA = jobs.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")

            jobs.markRunning(jobA.jobId, AnalysisStage.BRIEFING)
            jobs.keepInBackground(jobA.jobId)
            val stored = history.saveForJob(jobA.jobId, analysis("Rq5iOD-mcEI", "Background Briefing"))

            assertNotNull(history.find(stored.briefingId))
            assertTrue(jobs.unconsumedTerminal.first().none { it.jobId == jobA.jobId })
        } finally {
            database.close()
        }
    }

    @Test
    fun backgroundFocusedJob_becomesVisibleInUnconsumedTerminalWhenItFails() = runBlocking {
        val database = openDatabase()
        try {
            var now = 1_000L
            val jobs = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val jobA = jobs.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")

            jobs.markRunning(jobA.jobId, AnalysisStage.BRIEFING)
            jobs.keepInBackground(jobA.jobId)
            assertTrue(jobs.find(jobA.jobId)?.isBackground == true)

            assertTrue(jobs.markFailed(jobA.jobId, "BRIEFING_PIPELINE_ERROR"))
            assertEquals(listOf(jobA.jobId), jobs.unconsumedTerminal.first().map { it.jobId })
            assertFalse(jobs.find(jobA.jobId)?.isBackground == true)

            assertTrue(jobs.consumeResult(jobA.jobId))
            assertTrue(jobs.unconsumedTerminal.first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun twoParallelJobsForSameVideo_commitTwoDistinctBriefings() = runBlocking {
        val database = openDatabase()
        try {
            var now = 1_000L
            val jobs = AnalysisJobRepository(database.analysisJobDao()) { ++now }
            val history = BriefingHistoryRepository(database.briefingDao())
            val sameUrl = "https://www.youtube.com/watch?v=Rq5iOD-mcEI"
            val jobA = jobs.create(sameUrl)
            val jobB = jobs.create(sameUrl)

            val first = history.saveForJob(jobA.jobId, analysis("Rq5iOD-mcEI", "Briefing 1"))
            val second = history.saveForJob(jobB.jobId, analysis("Rq5iOD-mcEI", "Briefing 2"))

            assertNotEquals(first.briefingId, second.briefingId)
            assertEquals(2, history.history.first().size)
            assertEquals(AnalysisJobStatus.SUCCEEDED, jobs.find(jobA.jobId)?.status)
            assertEquals(AnalysisJobStatus.SUCCEEDED, jobs.find(jobB.jobId)?.status)
        } finally {
            database.close()
        }
    }

    private fun openDatabase(): LmaaDatabase = Room.databaseBuilder(
        context,
        LmaaDatabase::class.java,
        databaseName,
    ).addMigrations(LmaaDatabase.MIGRATION_1_2, LmaaDatabase.MIGRATION_2_3, LmaaDatabase.MIGRATION_3_4).build()

    private fun analysis(videoId: String, markdown: String) = CompletedAnalysis(
        canonicalUrl = "https://www.youtube.com/watch?v=$videoId",
        transcript = TranscriptDocument(
            videoId = videoId,
            languageCode = "de",
            isGenerated = true,
            provider = "primary",
            segments = listOf(TranscriptSegment("Synthetischer Inhalt", 0.0, 1.0)),
        ),
        metadata = VideoMetadata(
            videoId = videoId,
            title = "Testvideo $videoId",
            channelId = null,
            channelTitle = "Testkanal",
            publishedAt = null,
            durationIso8601 = null,
            durationSeconds = null,
            thumbnailUrl = "https://example.test/thumbnail.jpg",
            fetchedAt = Instant.EPOCH,
        ),
        briefing = BriefingDocument(
            markdown = markdown,
            model = OpenAiResponsesClient.MODEL,
            mapChunkCount = 1,
        ),
    )
}
