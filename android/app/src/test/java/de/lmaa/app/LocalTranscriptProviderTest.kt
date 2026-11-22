package de.lmaa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTranscriptProviderTest {
    @Test
    fun `decode extracts sanitized embedded metadata from python json`() {
        val payload = """
            {
              "status": "ok",
              "videoId": "ABCDEFGHIJK",
              "languageCode": "de",
              "isGenerated": false,
              "provider": "youtube-transcript-api",
              "video_title": "  Titel\r\nmit\tSteuerzeichen\u0007  ",
              "video_author": "  Kanal\nName\u0000  ",
              "segments": [
                {"text": "Hallo", "startSeconds": 0.0, "durationSeconds": 1.5}
              ]
            }
        """.trimIndent()

        val result = TranscriptJsonDecoder.decode(payload) as TranscriptFetchResult.Success

        assertEquals("ABCDEFGHIJK", result.document.videoId)
        assertEquals(
            EmbeddedVideoMetadata(
                title = "Titel mit Steuerzeichen",
                channelTitle = "Kanal Name",
            ),
            result.embeddedMetadata,
        )
    }

    @Test
    fun `decode ignores absent null blank and non-string metadata fields safely`() {
        val payloads = listOf(
            """{"status":"ok","videoId":"ABCDEFGHIJK","languageCode":"de","isGenerated":false,"provider":"youtube-transcript-api","segments":[{"text":"A","startSeconds":0.0,"durationSeconds":1.0}]}""",
            """{"status":"ok","videoId":"ABCDEFGHIJK","languageCode":"de","isGenerated":false,"provider":"youtube-transcript-api","video_title":null,"video_author":null,"segments":[{"text":"A","startSeconds":0.0,"durationSeconds":1.0}]}""",
            """{"status":"ok","videoId":"ABCDEFGHIJK","languageCode":"de","isGenerated":false,"provider":"youtube-transcript-api","video_title":"   \n\t ","video_author":"\u0000\u001f","segments":[{"text":"A","startSeconds":0.0,"durationSeconds":1.0}]}""",
            """{"status":"ok","videoId":"ABCDEFGHIJK","languageCode":"de","isGenerated":false,"provider":"youtube-transcript-api","video_title":12345,"video_author":{"nested":true},"segments":[{"text":"A","startSeconds":0.0,"durationSeconds":1.0}]}""",
        )

        payloads.forEach { payload ->
            val result = TranscriptJsonDecoder.decode(payload) as TranscriptFetchResult.Success
            assertNull(result.embeddedMetadata)
        }
    }

    @Test
    fun `decode enforces metadata length limits without splitting surrogate pairs`() {
        val longTitle = "a".repeat(299) + "😀" + "b".repeat(50)
        val longAuthor = "c".repeat(199) + "😀" + "d".repeat(50)
        val payload = """
            {
              "status": "ok",
              "videoId": "ABCDEFGHIJK",
              "languageCode": "de",
              "isGenerated": false,
              "provider": "youtube-transcript-api",
              "video_title": "$longTitle",
              "video_author": "$longAuthor",
              "segments": [
                {"text": "Hallo", "startSeconds": 0.0, "durationSeconds": 1.0}
              ]
            }
        """.trimIndent()

        val result = TranscriptJsonDecoder.decode(payload) as TranscriptFetchResult.Success
        val embedded = result.embeddedMetadata
        assertNotNull(embedded)
        val title = embedded!!.title!!
        val author = embedded.channelTitle!!
        assertTrue(title.length <= VideoMetadata.MAX_TITLE_LENGTH)
        assertTrue(author.length <= VideoMetadata.MAX_CHANNEL_TITLE_LENGTH)
        assertFalse(title.last().isHighSurrogate())
        assertFalse(author.last().isHighSurrogate())
    }

    @Test
    fun `decode supports title without author`() {
        val payload = """
            {
              "status": "ok",
              "videoId": "ABCDEFGHIJK",
              "languageCode": "de",
              "isGenerated": false,
              "provider": "youtube-transcript-api",
              "video_title": "Nur Titel",
              "segments": [
                {"text": "Hallo", "startSeconds": 0.0, "durationSeconds": 1.0}
              ]
            }
        """.trimIndent()

        val result = TranscriptJsonDecoder.decode(payload) as TranscriptFetchResult.Success

        assertEquals(EmbeddedVideoMetadata(title = "Nur Titel", channelTitle = null), result.embeddedMetadata)
    }
}
