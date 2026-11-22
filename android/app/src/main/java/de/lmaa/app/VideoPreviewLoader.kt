package de.lmaa.app

import de.lmaa.app.history.BriefingHistoryItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class VideoPreviewMetadata(
    val title: String,
    val channelTitle: String = "",
)

internal fun parseYoutubeOpenTarget(input: String): YoutubeUrlParseResult.Success? =
    YoutubeUrlParser.parse(input) as? YoutubeUrlParseResult.Success

internal fun formatYoutubeInputLabel(
    defaultLabel: String,
    preview: VideoPreviewMetadata?,
): String {
    if (preview == null) return defaultLabel
    val cleanTitle = VideoMetadata.sanitizeTitle(preview.title) ?: return defaultLabel
    val cleanChannel = VideoMetadata.sanitizeChannelTitle(preview.channelTitle)
    return if (cleanChannel.isNullOrEmpty()) {
        cleanTitle
    } else {
        "$cleanTitle · $cleanChannel"
    }
}

internal class VideoPreviewLoader(
    private val metadataProvider: MetadataProvider = YoutubeOEmbedMetadataProvider(),
    private val maxCacheSize: Int = DEFAULT_MAX_CACHE_SIZE,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, VideoPreviewMetadata>(
        maxCacheSize,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, VideoPreviewMetadata>?,
        ): Boolean = size > maxCacheSize
    }

    init {
        require(maxCacheSize > 0) { "maxCacheSize must be positive" }
        require(debounceMillis >= 0L) { "debounceMillis must not be negative" }
    }

    fun lookupInstant(
        videoId: String,
        history: List<BriefingHistoryItem>,
    ): VideoPreviewMetadata? {
        if (!VIDEO_ID_PATTERN.matches(videoId)) return null
        findInHistory(videoId, history)?.let { return it }
        return synchronized(cacheLock) { cache[videoId] }
    }

    suspend fun load(
        videoId: String,
        history: List<BriefingHistoryItem>,
    ): VideoPreviewMetadata? {
        lookupInstant(videoId, history)?.let { return it }
        if (!VIDEO_ID_PATTERN.matches(videoId)) return null

        if (debounceMillis > 0L) {
            delay(debounceMillis)
        }

        return withContext(ioDispatcher) {
            val result = try {
                metadataProvider.fetch(videoId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                return@withContext null
            }

            if (result !is MetadataFetchResult.Success) {
                return@withContext null
            }

            val cleanTitle = VideoMetadata.sanitizeTitle(result.metadata.title)
                ?: return@withContext null
            if (VideoMetadata.isFallbackVideoTitle(videoId, cleanTitle)) {
                return@withContext null
            }
            val cleanChannel = VideoMetadata.sanitizeChannelTitle(result.metadata.channelTitle)
                .orEmpty()
            val preview = VideoPreviewMetadata(
                title = cleanTitle,
                channelTitle = cleanChannel,
            )
            synchronized(cacheLock) {
                cache[videoId] = preview
            }
            preview
        }
    }

    suspend fun loadForInput(
        input: String,
        history: List<BriefingHistoryItem>,
    ): VideoPreviewMetadata? {
        val parsed = parseYoutubeOpenTarget(input) ?: return null
        return load(parsed.videoId, history)
    }

    private fun findInHistory(
        videoId: String,
        history: List<BriefingHistoryItem>,
    ): VideoPreviewMetadata? {
        for (item in history) {
            if (item.videoId != videoId) continue
            val cleanTitle = VideoMetadata.sanitizeTitle(item.title) ?: continue
            if (VideoMetadata.isFallbackVideoTitle(videoId, cleanTitle)) continue
            val cleanChannel = VideoMetadata.sanitizeChannelTitle(item.channelTitle).orEmpty()
            return VideoPreviewMetadata(
                title = cleanTitle,
                channelTitle = cleanChannel,
            )
        }
        return null
    }

    companion object {
        const val DEFAULT_MAX_CACHE_SIZE: Int = 64
        const val DEFAULT_DEBOUNCE_MILLIS: Long = 250L
        private val VIDEO_ID_PATTERN = Regex("^[A-Za-z0-9_-]{11}$")
    }
}
