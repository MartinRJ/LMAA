package de.lmaa.app

import de.lmaa.app.history.BriefingHistoryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortVideoQueryTest {
    private fun historyItem(
        videoId: String = "JBZL_ln-k6k",
        title: String = "Beispiel-Briefing",
        channelTitle: String = "Beispielkanal",
    ): BriefingHistoryItem = BriefingHistoryItem(
        briefingId = 1L,
        videoId = videoId,
        title = title,
        channelTitle = channelTitle,
        model = "gpt-5.6-sol",
        styleName = "Standard",
        createdAtEpochMillis = 0L,
    )

    @Test
    fun `formats validated videoId as short video query`() {
        assertEquals("?v=JBZL_ln-k6k", formatShortVideoQuery("JBZL_ln-k6k"))
        assertEquals("?v=dQw4w9WgXcQ", formatShortVideoQuery("dQw4w9WgXcQ"))
    }

    @Test
    fun `trims surrounding whitespace around videoId`() {
        assertEquals("?v=JBZL_ln-k6k", formatShortVideoQuery("  JBZL_ln-k6k \t\n "))
    }

    @Test
    fun `returns empty string for empty or blank videoId`() {
        assertEquals("", formatShortVideoQuery(""))
        assertEquals("", formatShortVideoQuery("   "))
        assertEquals("", formatShortVideoQuery("\t\n"))
    }

    @Test
    fun `appends short video query to metadata line when videoId is present`() {
        assertEquals(
            "Modell: gpt-5.6-sol · Transkript: de · ?v=JBZL_ln-k6k",
            appendShortVideoQuery("Modell: gpt-5.6-sol · Transkript: de", "JBZL_ln-k6k"),
        )
        assertEquals(
            "Modell: gpt-5.6-sol · Transkript: de · ?v=JBZL_ln-k6k",
            appendShortVideoQuery("Modell: gpt-5.6-sol · Transkript: de", "  JBZL_ln-k6k "),
        )
    }

    @Test
    fun `keeps metadata line unchanged without trailing separator when videoId is blank`() {
        assertEquals(
            "Modell: gpt-5.6-sol · Transkript: de",
            appendShortVideoQuery("Modell: gpt-5.6-sol · Transkript: de", ""),
        )
        assertEquals(
            "Modell: gpt-5.6-sol · Transkript: de",
            appendShortVideoQuery("Modell: gpt-5.6-sol · Transkript: de", "   "),
        )
    }

    @Test
    fun `history search filter matches title, channel, videoId and short query`() {
        val item = historyItem()

        assertTrue(matchesHistoryQuery(item, ""))
        assertTrue(matchesHistoryQuery(item, "   "))
        assertTrue(matchesHistoryQuery(item, "beispiel-briefing"))
        assertTrue(matchesHistoryQuery(item, "BEISPIELKANAL"))
        assertTrue(matchesHistoryQuery(item, "JBZL_ln-k6k"))
        assertTrue(matchesHistoryQuery(item, "jbzl"))
        assertTrue(matchesHistoryQuery(item, "?v=JBZL_ln-k6k"))
        assertTrue(matchesHistoryQuery(item, "  ?v=jbzl  "))
        assertFalse(matchesHistoryQuery(item, "nicht-vorhanden"))
    }

    @Test
    fun `history search filter does not match short video query when videoId is blank`() {
        val item = historyItem(videoId = "   ")

        assertFalse(matchesHistoryQuery(item, "?v="))
        assertTrue(matchesHistoryQuery(item, "Beispiel"))
    }
}
