package de.lmaa.app

import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingPipelineTest {
    @Test
    fun `one action executes validation transcript metadata and briefing in order`() = runBlocking {
        val calls = mutableListOf<String>()
        val pipeline = BriefingPipeline(
            transcriptProvider = transcriptProvider(calls),
            metadataProvider = metadataProvider(calls),
            briefingCreator = briefingCreator(calls),
        )
        val stages = mutableListOf<AnalysisStage>()

        val result = pipeline.analyze("https://youtube.com/shorts/Rq5iOD-mcEI") {
            stages += it
        }

        assertTrue(result is AnalysisResult.Success)
        assertEquals(listOf("transcript", "metadata", "briefing"), calls)
        assertEquals(
            listOf(AnalysisStage.TRANSCRIPT, AnalysisStage.METADATA, AnalysisStage.BRIEFING),
            stages,
        )
        val analysis = (result as AnalysisResult.Success).analysis
        assertEquals("https://www.youtube.com/watch?v=Rq5iOD-mcEI", analysis.canonicalUrl)
        assertEquals("Testvideo", analysis.metadata.title)
        assertEquals("# Kernaussage\nInhalt", analysis.briefing.markdown)
    }

    @Test
    fun `invalid link stops before providers`() = runBlocking {
        val calls = mutableListOf<String>()
        val pipeline = BriefingPipeline(
            transcriptProvider = transcriptProvider(calls),
            metadataProvider = metadataProvider(calls),
            briefingCreator = briefingCreator(calls),
        )

        val result = pipeline.analyze("https://example.invalid/video")

        assertEquals(AnalysisResult.Failure("URL_INVALID"), result)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `transcript failure stops before external briefing requests`() = runBlocking {
        val calls = mutableListOf<String>()
        val pipeline = BriefingPipeline(
            transcriptProvider = object : TranscriptProvider {
                override suspend fun fetch(
                    videoId: String,
                    preferredLanguages: List<String>,
                ): TranscriptFetchResult {
                    calls += "transcript"
                    return TranscriptFetchResult.Failure("TRANSCRIPTS_DISABLED")
                }
            },
            metadataProvider = metadataProvider(calls),
            briefingCreator = briefingCreator(calls),
        )

        val result = pipeline.analyze("https://youtu.be/Rq5iOD-mcEI")

        assertEquals(AnalysisResult.Failure("TRANSCRIPTS_DISABLED"), result)
        assertEquals(listOf("transcript"), calls)
    }

    @Test
    fun `selected style is passed to generation and retained as snapshot`() = runBlocking {
        val calls = mutableListOf<String>()
        var receivedName = ""
        var receivedInstructions = ""
        val selected = BriefingStyleSnapshot(
            name = "Technisch",
            instructions = "Fokussiere Implementierungsdetails.",
            outputLanguage = "Deutsch",
        )
        val pipeline = BriefingPipeline(
            transcriptProvider = transcriptProvider(calls),
            metadataProvider = metadataProvider(calls),
            briefingCreator = object : BriefingCreator {
                override suspend fun create(
                    transcript: TranscriptDocument,
                    metadata: VideoMetadata,
                    canonicalUrl: String,
                    styleName: String,
                    styleInstructions: String,
                ): BriefingGenerationResult {
                    receivedName = styleName
                    receivedInstructions = styleInstructions
                    return BriefingGenerationResult.Success(
                        BriefingDocument("# Kernaussage\nInhalt", OpenAiResponsesClient.MODEL, 1),
                    )
                }
            },
        )

        val result = pipeline.analyze("https://youtu.be/Rq5iOD-mcEI", selected)
            as AnalysisResult.Success

        assertEquals("Technisch", receivedName)
        assertTrue(receivedInstructions.contains("Fokussiere Implementierungsdetails."))
        assertTrue(receivedInstructions.contains("Ausgabesprache: Deutsch"))
        assertEquals(selected, result.analysis.style)
    }

    @Test
    fun `oEmbed 401 and 403 fall back to embedded transcript metadata`() = runBlocking {
        listOf("OEMBED_HTTP_401", "OEMBED_HTTP_403").forEach { errorCode ->
            var capturedMetadata: VideoMetadata? = null
            val pipeline = BriefingPipeline(
                transcriptProvider = object : TranscriptProvider {
                    override suspend fun fetch(
                        videoId: String,
                        preferredLanguages: List<String>,
                    ): TranscriptFetchResult = TranscriptFetchResult.Success(
                        document = transcript(videoId),
                        embeddedMetadata = EmbeddedVideoMetadata(
                            title = "Eingebetteter Titel",
                            channelTitle = "Eingebetteter Kanal",
                        ),
                    )
                },
                metadataProvider = object : MetadataProvider {
                    override suspend fun fetch(videoId: String): MetadataFetchResult =
                        MetadataFetchResult.Failure(errorCode)
                },
                briefingCreator = object : BriefingCreator {
                    override suspend fun create(
                        transcript: TranscriptDocument,
                        metadata: VideoMetadata,
                        canonicalUrl: String,
                        styleName: String,
                        styleInstructions: String,
                    ): BriefingGenerationResult {
                        capturedMetadata = metadata
                        return BriefingGenerationResult.Success(
                            BriefingDocument("# Kernaussage\nInhalt", OpenAiResponsesClient.MODEL, 1),
                        )
                    }
                },
            )

            val result = pipeline.analyze("https://youtu.be/Rq5iOD-mcEI") as AnalysisResult.Success

            assertEquals("Eingebetteter Titel", result.analysis.metadata.title)
            assertEquals("Eingebetteter Kanal", result.analysis.metadata.channelTitle)
            assertEquals("", result.analysis.metadata.thumbnailUrl)
            assertEquals(result.analysis.metadata, capturedMetadata)
        }
    }

    @Test
    fun `oEmbed 401 and 403 degrade to VideoMetadata fallback when embedded metadata has no title`() = runBlocking {
        val scenarios = listOf(
            "OEMBED_HTTP_401" to null,
            "OEMBED_HTTP_403" to null,
            "OEMBED_HTTP_401" to EmbeddedVideoMetadata(title = null, channelTitle = "Kanal ohne Titel"),
            "OEMBED_HTTP_403" to EmbeddedVideoMetadata(title = "   ", channelTitle = "Kanal"),
        )

        scenarios.forEach { (errorCode, embedded) ->
            val pipeline = BriefingPipeline(
                transcriptProvider = object : TranscriptProvider {
                    override suspend fun fetch(
                        videoId: String,
                        preferredLanguages: List<String>,
                    ): TranscriptFetchResult = TranscriptFetchResult.Success(
                        document = transcript(videoId),
                        embeddedMetadata = embedded,
                    )
                },
                metadataProvider = object : MetadataProvider {
                    override suspend fun fetch(videoId: String): MetadataFetchResult =
                        MetadataFetchResult.Failure(errorCode)
                },
                briefingCreator = briefingCreator(mutableListOf()),
            )

            val result = pipeline.analyze("https://youtu.be/Rq5iOD-mcEI") as AnalysisResult.Success

            assertEquals("YouTube-Video (?v=Rq5iOD-mcEI)", result.analysis.metadata.title)
            assertEquals("", result.analysis.metadata.channelTitle)
            assertEquals("", result.analysis.metadata.thumbnailUrl)
            assertTrue(VideoMetadata.isFallbackVideoTitle("Rq5iOD-mcEI", result.analysis.metadata.title))
        }
    }

    @Test
    fun `oEmbed success takes precedence over embedded metadata`() = runBlocking {
        val pipeline = BriefingPipeline(
            transcriptProvider = object : TranscriptProvider {
                override suspend fun fetch(
                    videoId: String,
                    preferredLanguages: List<String>,
                ): TranscriptFetchResult = TranscriptFetchResult.Success(
                    document = transcript(videoId),
                    embeddedMetadata = EmbeddedVideoMetadata(
                        title = "Innertube Titel",
                        channelTitle = "Innertube Kanal",
                    ),
                )
            },
            metadataProvider = metadataProvider(mutableListOf()),
            briefingCreator = briefingCreator(mutableListOf()),
        )

        val result = pipeline.analyze("https://youtu.be/Rq5iOD-mcEI") as AnalysisResult.Success

        assertEquals("Testvideo", result.analysis.metadata.title)
        assertEquals("Testkanal", result.analysis.metadata.channelTitle)
        assertEquals("https://example.test/thumbnail.jpg", result.analysis.metadata.thumbnailUrl)
    }

    @Test
    fun `non-auth oEmbed errors still fail pipeline without degrading`() = runBlocking {
        val nonFallbackErrors = listOf(
            "VIDEO_NOT_FOUND",
            "OEMBED_HTTP_503",
            "OEMBED_NETWORK_ERROR",
            "OEMBED_MALFORMED_RESPONSE",
        )

        nonFallbackErrors.forEach { errorCode ->
            val calls = mutableListOf<String>()
            val pipeline = BriefingPipeline(
                transcriptProvider = object : TranscriptProvider {
                    override suspend fun fetch(
                        videoId: String,
                        preferredLanguages: List<String>,
                    ): TranscriptFetchResult {
                        calls += "transcript"
                        return TranscriptFetchResult.Success(
                            document = transcript(videoId),
                            embeddedMetadata = EmbeddedVideoMetadata("Vorhandener Titel", "Kanal"),
                        )
                    }
                },
                metadataProvider = object : MetadataProvider {
                    override suspend fun fetch(videoId: String): MetadataFetchResult {
                        calls += "metadata"
                        return MetadataFetchResult.Failure(errorCode)
                    }
                },
                briefingCreator = briefingCreator(calls),
            )

            val result = pipeline.analyze("https://youtu.be/Rq5iOD-mcEI")

            assertEquals(AnalysisResult.Failure(errorCode), result)
            assertEquals(listOf("transcript", "metadata"), calls)
        }
    }

    private fun transcriptProvider(calls: MutableList<String>) = object : TranscriptProvider {
        override suspend fun fetch(
            videoId: String,
            preferredLanguages: List<String>,
        ): TranscriptFetchResult {
            calls += "transcript"
            return TranscriptFetchResult.Success(transcript(videoId))
        }
    }

    private fun metadataProvider(calls: MutableList<String>) = object : MetadataProvider {
        override suspend fun fetch(videoId: String): MetadataFetchResult {
            calls += "metadata"
            return MetadataFetchResult.Success(metadata(videoId))
        }
    }

    private fun briefingCreator(calls: MutableList<String>) = object : BriefingCreator {
        override suspend fun create(
            transcript: TranscriptDocument,
            metadata: VideoMetadata,
            canonicalUrl: String,
            styleName: String,
            styleInstructions: String,
        ): BriefingGenerationResult {
            calls += "briefing"
            return BriefingGenerationResult.Success(
                BriefingDocument("# Kernaussage\nInhalt", OpenAiResponsesClient.MODEL, 1),
            )
        }
    }

    private fun transcript(videoId: String) = TranscriptDocument(
        videoId = videoId,
        languageCode = "de",
        isGenerated = true,
        provider = "primary",
        segments = listOf(TranscriptSegment("Inhalt", 0.0, 1.0)),
    )

    private fun metadata(videoId: String) = VideoMetadata(
        videoId = videoId,
        title = "Testvideo",
        channelId = null,
        channelTitle = "Testkanal",
        publishedAt = null,
        durationIso8601 = null,
        durationSeconds = null,
        thumbnailUrl = "https://example.test/thumbnail.jpg",
        fetchedAt = Instant.EPOCH,
    )
}
