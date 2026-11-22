package de.lmaa.app.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.lmaa.app.BriefingDocument
import de.lmaa.app.CompletedAnalysis
import de.lmaa.app.OpenAiResponsesClient
import de.lmaa.app.TranscriptDocument
import de.lmaa.app.TranscriptSegment
import de.lmaa.app.VideoMetadata
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BriefingHistoryRepositoryInstrumentedTest {
    private lateinit var context: Context
    private val databaseName = "lmaa-history-instrumented-test.db"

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
    fun history_isImmutableAndReadableAfterDatabaseReopen() = runBlocking {
        var database = openDatabase()
        var repository = BriefingHistoryRepository(database.briefingDao())

        val first = repository.save(analysis("Erstes Briefing"))
        val second = repository.save(analysis("Zweites Briefing"))

        assertNotEquals(first.briefingId, second.briefingId)
        assertEquals(2, repository.history.first().size)
        assertEquals("Erstes Briefing", repository.find(first.briefingId)?.markdown)
        assertEquals("Zweites Briefing", repository.find(second.briefingId)?.markdown)
        assertEquals(second.briefingId, repository.findLatest(first.canonicalUrl)?.briefingId)

        database.close()
        database = openDatabase()
        repository = BriefingHistoryRepository(database.briefingDao())

        val restored = repository.find(first.briefingId)
        assertNotNull(restored)
        assertEquals("Erstes Briefing", restored?.markdown)
        assertEquals("Testvideo", restored?.title)
        assertEquals("https://www.youtube.com/watch?v=Rq5iOD-mcEI", restored?.canonicalUrl)
        assertEquals(second.briefingId, repository.findLatest(first.canonicalUrl)?.briefingId)
        database.close()
    }

    @Test
    fun completedAnalysis_andJobCompletion_areCommittedAtomically() = runBlocking {
        val database = openDatabase()
        val jobs = AnalysisJobRepository(database.analysisJobDao())
        val history = BriefingHistoryRepository(database.briefingDao())
        val job = jobs.create("https://www.youtube.com/watch?v=Rq5iOD-mcEI")

        val stored = history.saveForJob(job.jobId, analysis("Atomarer Abschluss"))

        val completedJob = jobs.find(job.jobId)
        assertEquals(AnalysisJobStatus.SUCCEEDED, completedJob?.status)
        assertEquals(stored.briefingId, completedJob?.briefingId)
        assertEquals("Atomarer Abschluss", history.find(stored.briefingId)?.markdown)

        var duplicateRejected = false
        try {
            history.saveForJob(job.jobId, analysis("Unzulässiges Duplikat"))
        } catch (_: IllegalStateException) {
            duplicateRejected = true
        }
        assertTrue(duplicateRejected)
        assertEquals(1, history.history.first().size)
        assertEquals("Atomarer Abschluss", history.find(stored.briefingId)?.markdown)
        database.close()
    }

    @Test
    fun delete_removesOnlySelectedBriefing_andSurvivesDatabaseReopen() = runBlocking {
        var database = openDatabase()
        var repository = BriefingHistoryRepository(database.briefingDao())
        val first = repository.save(analysis("Zu löschen"))
        val second = repository.save(analysis("Bleibt erhalten"))

        assertTrue(repository.delete(first.briefingId))
        assertEquals(null, repository.find(first.briefingId))
        assertEquals("Bleibt erhalten", repository.find(second.briefingId)?.markdown)
        assertEquals(listOf(second.briefingId), repository.history.first().map { it.briefingId })
        assertEquals(false, repository.delete(first.briefingId))

        database.close()
        database = openDatabase()
        repository = BriefingHistoryRepository(database.briefingDao())

        assertEquals(null, repository.find(first.briefingId))
        assertEquals("Bleibt erhalten", repository.find(second.briefingId)?.markdown)
        database.close()
    }

    @Test
    fun updateVideoTitleAndChannel_reactivelyUpdateObserveBriefingAndHistory() = runBlocking {
        var database = openDatabase()
        var repository = BriefingHistoryRepository(database.briefingDao())
        val stored = repository.save(
            analysis(
                markdown = "Degradierter Start",
                title = VideoMetadata.fallbackTitleFor("Rq5iOD-mcEI"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )

        assertFalse(repository.updateVideoTitle(stored.videoId, "   "))
        assertTrue(repository.updateVideoTitle(stored.videoId, "  Manueller\nTitel  "))
        assertTrue(repository.updateVideoChannel(stored.videoId, "  Manueller Kanal  "))

        val updatedDetail = withTimeout(5_000) {
            repository.observeBriefing(stored.briefingId).first {
                it?.title == "Manueller Titel" && it.channelTitle == "Manueller Kanal"
            }
        }
        val updatedHistory = withTimeout(5_000) {
            repository.history.first { items ->
                items.singleOrNull()?.let {
                    it.title == "Manueller Titel" && it.channelTitle == "Manueller Kanal"
                } == true
            }
        }

        assertEquals("Manueller Titel", updatedDetail?.title)
        assertEquals("Manueller Kanal", updatedDetail?.channelTitle)
        assertEquals(1, updatedHistory.size)

        assertTrue(repository.updateVideoChannel(stored.videoId, "   "))
        val clearedDetail = withTimeout(5_000) {
            repository.observeBriefing(stored.briefingId).first { it?.channelTitle == "" }
        }
        val clearedHistory = withTimeout(5_000) {
            repository.history.first { it.singleOrNull()?.channelTitle == "" }
        }
        assertEquals("", clearedDetail?.channelTitle)
        assertEquals("", clearedHistory.single().channelTitle)

        database.close()
        database = openDatabase()
        repository = BriefingHistoryRepository(database.briefingDao())

        val reopened = repository.find(stored.briefingId)
        assertEquals("Manueller Titel", reopened?.title)
        assertEquals("", reopened?.channelTitle)
        database.close()
    }

    @Test
    fun upsertVideoPreservingMetadata_protectsManualEditsAgainstFallbackAndEmptyChannel() = runBlocking {
        val database = openDatabase()
        val repository = BriefingHistoryRepository(database.briefingDao())

        val first = repository.save(
            analysis(
                markdown = "Erstes Briefing",
                title = VideoMetadata.fallbackTitleFor("Rq5iOD-mcEI"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )
        assertTrue(repository.updateVideoTitle(first.videoId, "Kuratiert durch Nutzer"))
        assertTrue(repository.updateVideoChannel(first.videoId, "Kuratierter Kanal"))

        val second = repository.save(
            analysis(
                markdown = "Zweites Briefing mit Fallback",
                title = VideoMetadata.fallbackTitleFor("Rq5iOD-mcEI"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )

        assertEquals("Kuratiert durch Nutzer", second.title)
        assertEquals("Kuratierter Kanal", second.channelTitle)
        assertEquals("Kuratiert durch Nutzer", repository.observeBriefing(first.briefingId).first()?.title)
        assertEquals("Kuratierter Kanal", repository.observeBriefing(first.briefingId).first()?.channelTitle)
        assertTrue(
            repository.history.first().all {
                it.title == "Kuratiert durch Nutzer" && it.channelTitle == "Kuratierter Kanal"
            },
        )
        database.close()
    }

    private fun openDatabase(): LmaaDatabase = Room.databaseBuilder(
        context,
        LmaaDatabase::class.java,
        databaseName,
    ).build()

    private fun analysis(
        markdown: String,
        title: String = "Testvideo",
        channelTitle: String = "Testkanal",
        thumbnailUrl: String = "https://example.test/thumbnail.jpg",
    ) = CompletedAnalysis(
        canonicalUrl = "https://www.youtube.com/watch?v=Rq5iOD-mcEI",
        transcript = TranscriptDocument(
            videoId = "Rq5iOD-mcEI",
            languageCode = "en",
            isGenerated = true,
            provider = "primary",
            segments = listOf(TranscriptSegment("Testinhalt", 0.0, 1.0)),
        ),
        metadata = VideoMetadata(
            videoId = "Rq5iOD-mcEI",
            title = title,
            channelId = null,
            channelTitle = channelTitle,
            publishedAt = null,
            durationIso8601 = null,
            durationSeconds = null,
            thumbnailUrl = thumbnailUrl,
            fetchedAt = Instant.EPOCH,
        ),
        briefing = BriefingDocument(
            markdown = markdown,
            model = OpenAiResponsesClient.MODEL,
            mapChunkCount = 1,
        ),
    )
}
