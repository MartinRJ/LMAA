package de.lmaa.app

import de.lmaa.app.history.BriefingHistoryItem
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeInputPreviewTest {
    private val validVideoId = "dQw4w9WgXcQ"
    private val secondVideoId = "Rq5iOD-mcEI"
    private val thirdVideoId = "JBZL_ln-k6k"

    private fun historyItem(
        videoId: String = validVideoId,
        title: String = "Lokaler Titel",
        channelTitle: String = "Lokaler Kanal",
    ): BriefingHistoryItem = BriefingHistoryItem(
        briefingId = 1L,
        videoId = videoId,
        title = title,
        channelTitle = channelTitle,
        model = "gpt-5.6-sol",
        styleName = "Standard",
        createdAtEpochMillis = 1_700_000_000_000L,
    )

    private fun metadata(
        videoId: String = validVideoId,
        title: String = "oEmbed Titel",
        channelTitle: String = "oEmbed Kanal",
    ): VideoMetadata = VideoMetadata(
        videoId = videoId,
        title = title,
        channelId = null,
        channelTitle = channelTitle,
        publishedAt = null,
        durationIso8601 = null,
        durationSeconds = null,
        thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
        fetchedAt = Instant.EPOCH,
    )

    private class FakeMetadataProvider(
        private val responder: suspend (String) -> MetadataFetchResult,
    ) : MetadataProvider {
        val requestedVideoIds = mutableListOf<String>()

        override suspend fun fetch(videoId: String): MetadataFetchResult {
            requestedVideoIds += videoId
            return responder(videoId)
        }
    }

    @Test
    fun `formatYoutubeInputLabel returns default label when preview is null`() {
        assertEquals(
            "YouTube-Link",
            formatYoutubeInputLabel(defaultLabel = "YouTube-Link", preview = null),
        )
    }

    @Test
    fun `formatYoutubeInputLabel formats title and channel separated by middle dot`() {
        val label = formatYoutubeInputLabel(
            defaultLabel = "YouTube-Link",
            preview = VideoPreviewMetadata(title = "Android 13 Deep Dive", channelTitle = "Tech Kanal"),
        )

        assertEquals("Android 13 Deep Dive · Tech Kanal", label)
    }

    @Test
    fun `formatYoutubeInputLabel omits separator when channel is empty or blank`() {
        listOf("", "   ", "\t\n").forEach { blankChannel ->
            val label = formatYoutubeInputLabel(
                defaultLabel = "YouTube-Link",
                preview = VideoPreviewMetadata(title = "Nur ein Titel", channelTitle = blankChannel),
            )

            assertEquals("Nur ein Titel", label)
        }
    }

    @Test
    fun `formatYoutubeInputLabel falls back to default label when title is blank or control chars only`() {
        listOf("", "   ", "\t\r\n", "\u0000\u001f\u007f").forEach { blankTitle ->
            val label = formatYoutubeInputLabel(
                defaultLabel = "YouTube-Link",
                preview = VideoPreviewMetadata(title = blankTitle, channelTitle = "Tech Kanal"),
            )

            assertEquals("YouTube-Link", label)
        }
    }

    @Test
    fun `formatYoutubeInputLabel sanitizes whitespace and control characters`() {
        val label = formatYoutubeInputLabel(
            defaultLabel = "YouTube-Link",
            preview = VideoPreviewMetadata(
                title = "  Titel\nmit\tSteuerzeichen\u0007  ",
                channelTitle = "  Kanal\r\nName  ",
            ),
        )

        assertEquals("Titel mit Steuerzeichen · Kanal Name", label)
    }

    @Test
    fun `parseYoutubeOpenTarget returns canonical HTTPS URL for valid YouTube inputs`() {
        val expected = YoutubeUrlParseResult.Success(
            videoId = validVideoId,
            canonicalUrl = "https://www.youtube.com/watch?v=$validVideoId",
        )

        assertEquals(expected, parseYoutubeOpenTarget("https://www.youtube.com/watch?v=$validVideoId"))
        assertEquals(expected, parseYoutubeOpenTarget("https://youtu.be/$validVideoId?si=abc"))
        assertEquals(expected, parseYoutubeOpenTarget("https://www.youtube.com/shorts/$validVideoId"))
        assertEquals(expected, parseYoutubeOpenTarget("Schau dir das an: https://m.youtube.com/watch?v=$validVideoId!"))
    }

    @Test
    fun `parseYoutubeOpenTarget returns null for blank invalid or ambiguous inputs`() {
        assertNull(parseYoutubeOpenTarget(""))
        assertNull(parseYoutubeOpenTarget("   "))
        assertNull(parseYoutubeOpenTarget("kein link"))
        assertNull(parseYoutubeOpenTarget("https://example.com/watch?v=$validVideoId"))
        assertNull(parseYoutubeOpenTarget("https://youtu.be/zu-kurz"))
        assertNull(
            parseYoutubeOpenTarget(
                "https://youtu.be/$validVideoId https://youtu.be/$secondVideoId",
            ),
        )
    }

    @Test
    fun `loader returns instant hit from local history without calling network`() = runBlocking {
        val provider = FakeMetadataProvider {
            MetadataFetchResult.Success(metadata(title = "Netzwerk Titel", channelTitle = "Netzwerk Kanal"))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )
        val history = listOf(
            historyItem(videoId = validVideoId, title = "Gespeicherter Titel", channelTitle = "Gespeicherter Kanal"),
        )

        val instant = loader.lookupInstant(validVideoId, history)
        val loaded = loader.load(validVideoId, history)

        assertEquals(VideoPreviewMetadata("Gespeicherter Titel", "Gespeicherter Kanal"), instant)
        assertEquals(VideoPreviewMetadata("Gespeicherter Titel", "Gespeicherter Kanal"), loaded)
        assertTrue(provider.requestedVideoIds.isEmpty())
    }

    @Test
    fun `loader ignores fallback video title in history and resolves via oEmbed`() = runBlocking {
        val provider = FakeMetadataProvider { id ->
            MetadataFetchResult.Success(metadata(videoId = id, title = "Echter oEmbed Titel", channelTitle = "Kanal A"))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )
        val history = listOf(
            historyItem(
                videoId = validVideoId,
                title = VideoMetadata.fallbackTitleFor(validVideoId),
                channelTitle = "",
            ),
        )

        assertNull(loader.lookupInstant(validVideoId, history))

        val loaded = loader.load(validVideoId, history)

        assertEquals(VideoPreviewMetadata("Echter oEmbed Titel", "Kanal A"), loaded)
        assertEquals(listOf(validVideoId), provider.requestedVideoIds)
    }

    @Test
    fun `loader caches oEmbed success so second call performs zero network requests`() = runBlocking {
        val provider = FakeMetadataProvider { id ->
            MetadataFetchResult.Success(metadata(videoId = id, title = "Gecachter Titel", channelTitle = "Cache Kanal"))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        val first = loader.load(validVideoId, emptyList())
        val instantAfterFirst = loader.lookupInstant(validVideoId, emptyList())
        val second = loader.load(validVideoId, emptyList())

        val expected = VideoPreviewMetadata("Gecachter Titel", "Cache Kanal")
        assertEquals(expected, first)
        assertEquals(expected, instantAfterFirst)
        assertEquals(expected, second)
        assertEquals(1, provider.requestedVideoIds.size)
    }

    @Test
    fun `loader prefers updated local history over previously cached oEmbed entry`() = runBlocking {
        val provider = FakeMetadataProvider { id ->
            MetadataFetchResult.Success(metadata(videoId = id, title = "Alter oEmbed Titel", channelTitle = "Alter Kanal"))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        val initial = loader.load(validVideoId, emptyList())
        assertEquals(VideoPreviewMetadata("Alter oEmbed Titel", "Alter Kanal"), initial)

        val updatedHistory = listOf(
            historyItem(videoId = validVideoId, title = "Bearbeiteter Titel", channelTitle = "Bearbeiteter Kanal"),
        )
        val afterEdit = loader.lookupInstant(validVideoId, updatedHistory)

        assertEquals(VideoPreviewMetadata("Bearbeiteter Titel", "Bearbeiteter Kanal"), afterEdit)
        assertEquals(1, provider.requestedVideoIds.size)
    }

    @Test
    fun `loader evicts least recently used entry when cache exceeds maxCacheSize`() = runBlocking {
        val provider = FakeMetadataProvider { id ->
            MetadataFetchResult.Success(metadata(videoId = id, title = "Titel $id", channelTitle = "Kanal"))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            maxCacheSize = 2,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        loader.load(validVideoId, emptyList())
        loader.load(secondVideoId, emptyList())
        // Touch validVideoId so secondVideoId becomes least recently used.
        assertEquals(VideoPreviewMetadata("Titel $validVideoId", "Kanal"), loader.lookupInstant(validVideoId, emptyList()))
        loader.load(thirdVideoId, emptyList())

        assertEquals(VideoPreviewMetadata("Titel $validVideoId", "Kanal"), loader.lookupInstant(validVideoId, emptyList()))
        assertEquals(VideoPreviewMetadata("Titel $thirdVideoId", "Kanal"), loader.lookupInstant(thirdVideoId, emptyList()))
        assertNull(loader.lookupInstant(secondVideoId, emptyList()))
    }

    @Test
    fun `loader returns null silently without throwing on oEmbed 401 404 or network failure`() = runBlocking {
        val failureCodes = listOf("OEMBED_HTTP_401", "VIDEO_NOT_FOUND", "OEMBED_NETWORK_ERROR")
        failureCodes.forEach { code ->
            val provider = FakeMetadataProvider { MetadataFetchResult.Failure(code) }
            val loader = VideoPreviewLoader(
                metadataProvider = provider,
                debounceMillis = 0L,
                ioDispatcher = Dispatchers.Unconfined,
            )

            assertNull(loader.load(validVideoId, emptyList()))
            assertNull(loader.lookupInstant(validVideoId, emptyList()))
            assertEquals(1, provider.requestedVideoIds.size)
        }

        val throwingProvider = FakeMetadataProvider { throw IllegalStateException("offline") }
        val loader = VideoPreviewLoader(
            metadataProvider = throwingProvider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )
        assertNull(loader.load(validVideoId, emptyList()))
    }

    @Test
    fun `loader rejects invalid videoId and invalid raw input with zero network calls`() = runBlocking {
        val provider = FakeMetadataProvider { id ->
            MetadataFetchResult.Success(metadata(videoId = id, title = "Sollte nicht geladen werden", channelTitle = ""))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        assertNull(loader.lookupInstant("", emptyList()))
        assertNull(loader.lookupInstant("invalid-id", emptyList()))
        assertNull(loader.load("invalid-id", emptyList()))
        assertNull(loader.loadForInput("kein youtube link", emptyList()))
        assertNull(loader.loadForInput("https://example.com/watch?v=$validVideoId", emptyList()))
        assertTrue(provider.requestedVideoIds.isEmpty())

        val validResult = loader.loadForInput("https://youtu.be/$validVideoId?t=42", emptyList())
        assertEquals(VideoPreviewMetadata("Sollte nicht geladen werden", ""), validResult)
        assertEquals(listOf(validVideoId), provider.requestedVideoIds)
    }

    @Test(expected = CancellationException::class)
    fun `loader propagates CancellationException`() = runBlocking {
        val provider = FakeMetadataProvider { throw CancellationException("cancelled") }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 0L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        loader.load(validVideoId, emptyList())
        Unit
    }

    @Test
    fun `loader cancels during debounce without issuing a network request`() = runBlocking {
        val provider = FakeMetadataProvider { id ->
            MetadataFetchResult.Success(metadata(videoId = id, title = "Verspaeteter Titel", channelTitle = "Kanal"))
        }
        val loader = VideoPreviewLoader(
            metadataProvider = provider,
            debounceMillis = 5_000L,
            ioDispatcher = Dispatchers.Unconfined,
        )

        val job = launch {
            loader.load(validVideoId, emptyList())
        }
        delay(50L)
        job.cancel()
        job.join()

        assertTrue(provider.requestedVideoIds.isEmpty())
    }
}
