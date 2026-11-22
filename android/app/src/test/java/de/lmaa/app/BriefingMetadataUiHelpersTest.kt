package de.lmaa.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingMetadataUiHelpersTest {
    @Test
    fun `formatHistoryItemMetadata includes channel style time and short video query`() {
        val formatted = formatHistoryItemMetadata(
            channelTitle = "Beispielkanal",
            styleName = "Standard",
            formattedTime = "22.11.2026 04:00",
            videoId = "Rq5iOD-mcEI",
        )

        assertEquals(
            "Beispielkanal · Stil: Standard · 22.11.2026 04:00 · ?v=Rq5iOD-mcEI",
            formatted,
        )
    }

    @Test
    fun `formatHistoryItemMetadata omits leading separator when channelTitle is empty or blank`() {
        listOf("", "   ", "\t\n").forEach { blankChannel ->
            val formatted = formatHistoryItemMetadata(
                channelTitle = blankChannel,
                styleName = "Standard",
                formattedTime = "22.11.2026 04:00",
                videoId = "Rq5iOD-mcEI",
            )

            assertEquals(
                "Stil: Standard · 22.11.2026 04:00 · ?v=Rq5iOD-mcEI",
                formatted,
            )
            assertFalse(formatted.startsWith(" ·"))
        }
    }

    @Test
    fun `formatHistoryItemMetadata omits trailing separator when videoId is blank`() {
        val withChannel = formatHistoryItemMetadata(
            channelTitle = "Beispielkanal",
            styleName = "Standard",
            formattedTime = "22.11.2026 04:00",
            videoId = "   ",
        )
        val withoutChannel = formatHistoryItemMetadata(
            channelTitle = "",
            styleName = "Standard",
            formattedTime = "22.11.2026 04:00",
            videoId = "",
        )

        assertEquals("Beispielkanal · Stil: Standard · 22.11.2026 04:00", withChannel)
        assertEquals("Stil: Standard · 22.11.2026 04:00", withoutChannel)
    }

    @Test
    fun `canSaveEditedVideoTitle rejects blank and control-only drafts and accepts valid text`() {
        assertFalse(canSaveEditedVideoTitle(""))
        assertFalse(canSaveEditedVideoTitle("   \t\r\n  "))
        assertFalse(canSaveEditedVideoTitle("\u0000\u001f\u007f"))

        assertTrue(canSaveEditedVideoTitle("Mein korrigierter Titel"))
        assertTrue(canSaveEditedVideoTitle("  Titel mit Randleerzeichen  "))
        assertTrue(canSaveEditedVideoTitle("x".repeat(VideoMetadata.MAX_TITLE_LENGTH + 50)))
    }

    @Test
    fun `channel draft sanitization allows clearing to null and trims valid names`() {
        assertNull(VideoMetadata.sanitizeChannelTitle(""))
        assertNull(VideoMetadata.sanitizeChannelTitle("   \n\t "))
        assertEquals("Neuer Kanal", VideoMetadata.sanitizeChannelTitle("  Neuer\nKanal\u0007 "))
    }
}
