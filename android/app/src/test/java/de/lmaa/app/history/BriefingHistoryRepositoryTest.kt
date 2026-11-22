package de.lmaa.app.history

import de.lmaa.app.BriefingDocument
import de.lmaa.app.CompletedAnalysis
import de.lmaa.app.OpenAiResponsesClient
import de.lmaa.app.TranscriptDocument
import de.lmaa.app.TranscriptSegment
import de.lmaa.app.VideoMetadata
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingHistoryRepositoryTest {
    @Test
    fun `save preserves existing real title channel and thumbnail against fallback upsert`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)

        repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Echter Titel",
                channelTitle = "Echter Kanal",
                thumbnailUrl = "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            ),
        )
        val second = repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = VideoMetadata.fallbackTitleFor("ABCDEFGHIJK"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )

        assertEquals("Echter Titel", second.title)
        assertEquals("Echter Kanal", second.channelTitle)
        assertEquals(
            "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            dao.video("ABCDEFGHIJK")?.thumbnailUrl,
        )
    }

    @Test
    fun `saveForJob preserves existing metadata when degraded fallback arrives`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)

        repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Manuell Editiert",
                channelTitle = "Mein Kanal",
                thumbnailUrl = "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            ),
        )
        val saved = repository.saveForJob(
            jobId = UUID.randomUUID(),
            analysis = analysis(
                videoId = "ABCDEFGHIJK",
                title = VideoMetadata.fallbackTitleFor("ABCDEFGHIJK"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )

        assertEquals("Manuell Editiert", saved.title)
        assertEquals("Mein Kanal", saved.channelTitle)
        assertEquals(
            "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            dao.video("ABCDEFGHIJK")?.thumbnailUrl,
        )
    }

    @Test
    fun `save upgrades existing fallback title and empty fields when real metadata arrives`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)

        repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = VideoMetadata.fallbackTitleFor("ABCDEFGHIJK"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )
        val upgraded = repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Nachgelieferter Titel",
                channelTitle = "Nachgelieferter Kanal",
                thumbnailUrl = "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            ),
        )

        assertEquals("Nachgelieferter Titel", upgraded.title)
        assertEquals("Nachgelieferter Kanal", upgraded.channelTitle)
        assertEquals(
            "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            dao.video("ABCDEFGHIJK")?.thumbnailUrl,
        )
    }

    @Test
    fun `save preserves existing non-empty channel and thumbnail when stage 2 has empty values`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)

        repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Alter Titel",
                channelTitle = "Bestehender Kanal",
                thumbnailUrl = "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            ),
        )
        val updated = repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Aktualisierter Innertube Titel",
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )

        assertEquals("Aktualisierter Innertube Titel", updated.title)
        assertEquals("Bestehender Kanal", updated.channelTitle)
        assertEquals(
            "https://i.ytimg.com/vi/ABCDEFGHIJK/hqdefault.jpg",
            dao.video("ABCDEFGHIJK")?.thumbnailUrl,
        )
    }

    @Test
    fun `updateVideoTitle sanitizes trims limits length and updates history and detail flows`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)
        val stored = repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = VideoMetadata.fallbackTitleFor("ABCDEFGHIJK"),
                channelTitle = "",
                thumbnailUrl = "",
            ),
        )

        val updated = repository.updateVideoTitle(
            videoId = "ABCDEFGHIJK",
            title = "  Neuer\r\nTitel\t\u0007 " + "x".repeat(400),
        )

        assertTrue(updated)
        val detail = repository.observeBriefing(stored.briefingId).first()
        val historyItem = repository.history.first().single()
        assertNotNull(detail)
        assertTrue(detail!!.title.startsWith("Neuer Titel "))
        assertEquals(VideoMetadata.MAX_TITLE_LENGTH, detail.title.length)
        assertFalse(detail.title.contains('\n'))
        assertFalse(detail.title.contains('\r'))
        assertEquals(detail.title, historyItem.title)
    }

    @Test
    fun `updateVideoTitle rejects blank control-only or unknown video without mutating`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)
        val stored = repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Originaltitel",
                channelTitle = "Originalkanal",
                thumbnailUrl = "",
            ),
        )

        assertFalse(repository.updateVideoTitle("ABCDEFGHIJK", ""))
        assertFalse(repository.updateVideoTitle("ABCDEFGHIJK", "   \r\n\t  "))
        assertFalse(repository.updateVideoTitle("ABCDEFGHIJK", "\u0000\u001f"))
        assertFalse(repository.updateVideoTitle("", "Gültiger Titel"))
        assertFalse(repository.updateVideoTitle("UNKNOWN1234", "Gültiger Titel"))

        assertEquals("Originaltitel", repository.find(stored.briefingId)?.title)
    }

    @Test
    fun `updateVideoChannel sanitizes limits length allows clearing and updates flows`() = runBlocking {
        val dao = InMemoryBriefingDao()
        val repository = BriefingHistoryRepository(dao)
        val stored = repository.save(
            analysis(
                videoId = "ABCDEFGHIJK",
                title = "Titel",
                channelTitle = "Alter Kanal",
                thumbnailUrl = "",
            ),
        )

        val updated = repository.updateVideoChannel(
            videoId = "ABCDEFGHIJK",
            channelTitle = "  Kanal\nNeu\u0000 " + "y".repeat(250),
        )
        assertTrue(updated)
        val afterEdit = repository.observeBriefing(stored.briefingId).first()!!
        assertTrue(afterEdit.channelTitle.startsWith("Kanal Neu "))
        assertEquals(VideoMetadata.MAX_CHANNEL_TITLE_LENGTH, afterEdit.channelTitle.length)
        assertEquals(afterEdit.channelTitle, repository.history.first().single().channelTitle)

        val cleared = repository.updateVideoChannel("ABCDEFGHIJK", "   ")
        assertTrue(cleared)
        assertEquals("", repository.observeBriefing(stored.briefingId).first()!!.channelTitle)
        assertEquals("", repository.history.first().single().channelTitle)

        assertFalse(repository.updateVideoChannel("", "Kanal"))
        assertFalse(repository.updateVideoChannel("UNKNOWN1234", "Kanal"))
    }

    private fun analysis(
        videoId: String,
        title: String,
        channelTitle: String,
        thumbnailUrl: String,
    ) = CompletedAnalysis(
        canonicalUrl = "https://www.youtube.com/watch?v=$videoId",
        transcript = TranscriptDocument(
            videoId = videoId,
            languageCode = "de",
            isGenerated = false,
            provider = "youtube-transcript-api",
            segments = listOf(TranscriptSegment("Synthetischer Inhalt", 0.0, 1.0)),
        ),
        metadata = VideoMetadata(
            videoId = videoId,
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
            markdown = "# Kernaussage\nSynthetisch",
            model = OpenAiResponsesClient.MODEL,
            mapChunkCount = 1,
        ),
    )

    private class InMemoryBriefingDao : BriefingDao {
        private val videos = linkedMapOf<String, VideoEntity>()
        private val transcripts = linkedMapOf<Long, TranscriptEntity>()
        private val briefings = linkedMapOf<Long, BriefingEntity>()
        private var nextTranscriptId = 1L
        private var nextBriefingId = 1L
        private val revision = MutableStateFlow(0L)

        private fun bumpRevision() {
            revision.value += 1L
        }

        override suspend fun exportBriefings(): List<BriefingEntity> =
            briefings.values.sortedWith(compareBy({ it.createdAtEpochMillis }, { it.id }))

        override suspend fun findPortable(id: String): BriefingEntity? =
            briefings.values.firstOrNull { it.portableId == id }

        override suspend fun video(id: String): VideoEntity? = videos[id]

        override suspend fun transcript(id: Long): TranscriptEntity? = transcripts[id]

        override suspend fun briefingTranscript(id: Long): TranscriptEntity? =
            briefings[id]?.let { transcripts[it.transcriptId] }

        override suspend fun upsertVideo(video: VideoEntity) {
            videos[video.videoId] = video
            bumpRevision()
        }

        override suspend fun updateVideoTitle(videoId: String, title: String): Int {
            val current = videos[videoId] ?: return 0
            videos[videoId] = current.copy(title = title)
            bumpRevision()
            return 1
        }

        override suspend fun updateVideoChannel(videoId: String, channelTitle: String): Int {
            val current = videos[videoId] ?: return 0
            videos[videoId] = current.copy(channelTitle = channelTitle)
            bumpRevision()
            return 1
        }

        override suspend fun insertTranscript(transcript: TranscriptEntity): Long {
            val id = nextTranscriptId++
            transcripts[id] = transcript.copy(id = id)
            return id
        }

        override suspend fun insertBriefing(briefing: BriefingEntity): Long {
            val id = nextBriefingId++
            briefings[id] = briefing.copy(id = id)
            bumpRevision()
            return id
        }

        override suspend fun markAnalysisJobSucceeded(
            jobId: String,
            briefingId: Long,
            updatedAt: Long,
        ): Int = 1

        override fun observeHistory(): Flow<List<BriefingHistoryRow>> = revision.map {
            briefings.values
                .filter { it.status == "COMPLETED" }
                .sortedWith(compareByDescending<BriefingEntity> { it.createdAtEpochMillis }.thenByDescending { it.id })
                .mapNotNull { b ->
                    val v = videos[b.videoId] ?: return@mapNotNull null
                    BriefingHistoryRow(
                        briefingId = b.id,
                        videoId = v.videoId,
                        title = v.title,
                        channelTitle = v.channelTitle,
                        model = b.modelSnapshot,
                        styleName = b.styleNameSnapshot,
                        createdAtEpochMillis = b.createdAtEpochMillis,
                    )
                }
        }

        override fun observeBriefing(briefingId: Long): Flow<StoredBriefingRow?> = revision.map {
            buildStoredBriefingRow(briefingId)
        }

        override suspend fun findBriefing(briefingId: Long): StoredBriefingRow? =
            buildStoredBriefingRow(briefingId)

        override suspend fun findLatestBriefing(canonicalUrl: String): StoredBriefingRow? =
            briefings.values
                .filter { it.status == "COMPLETED" && videos[it.videoId]?.canonicalUrl == canonicalUrl }
                .sortedWith(compareByDescending<BriefingEntity> { it.createdAtEpochMillis }.thenByDescending { it.id })
                .firstOrNull()
                ?.let { buildStoredBriefingRow(it.id) }

        override suspend fun findDeleteTarget(briefingId: Long): BriefingDeleteTarget? =
            briefings[briefingId]?.let { BriefingDeleteTarget(it.transcriptId, it.videoId) }

        override suspend fun detachAnalysisJobs(briefingId: Long, deletedAt: Long) = Unit

        override suspend fun deleteBriefing(briefingId: Long): Int =
            if (briefings.remove(briefingId) != null) {
                bumpRevision()
                1
            } else {
                0
            }

        override suspend fun deleteOrphanTranscript(transcriptId: Long) {
            if (briefings.values.none { it.transcriptId == transcriptId }) {
                transcripts.remove(transcriptId)
            }
        }

        override suspend fun deleteOrphanVideo(videoId: String) {
            if (briefings.values.none { it.videoId == videoId } && transcripts.values.none { it.videoId == videoId }) {
                videos.remove(videoId)
            }
        }

        private fun buildStoredBriefingRow(briefingId: Long): StoredBriefingRow? {
            val b = briefings[briefingId]?.takeIf { it.status == "COMPLETED" } ?: return null
            val v = videos[b.videoId] ?: return null
            val t = transcripts[b.transcriptId] ?: return null
            return StoredBriefingRow(
                briefingId = b.id,
                videoId = v.videoId,
                canonicalUrl = v.canonicalUrl,
                title = v.title,
                channelTitle = v.channelTitle,
                model = b.modelSnapshot,
                styleName = b.styleNameSnapshot,
                styleInstructions = b.styleInstructionsSnapshot,
                styleOutputLanguage = b.styleOutputLanguageSnapshot,
                transcriptLanguage = t.languageCode,
                transcriptProvider = t.provider,
                markdown = b.markdown,
                createdAtEpochMillis = b.createdAtEpochMillis,
            )
        }
    }
}
