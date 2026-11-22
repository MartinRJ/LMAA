package de.lmaa.app

import de.lmaa.app.history.StoredBriefing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingExportTest {
    private fun sampleBriefing(
        title: String = "Titel\nmit Zeilenumbruch",
        channelTitle: String = "Testkanal",
    ) = StoredBriefing(
        briefingId = 7,
        videoId = "Rq5iOD-mcEI",
        canonicalUrl = "https://www.youtube.com/watch?v=Rq5iOD-mcEI",
        title = title,
        channelTitle = channelTitle,
        model = "gpt-5.6-sol",
        styleName = "Standard",
        styleInstructions = "Test",
        styleOutputLanguage = "Deutsch",
        transcriptLanguage = "de",
        transcriptProvider = "primary",
        markdown = "# Kernaussage\n\nInhalt",
        createdAtEpochMillis = 0,
    )

    @Test
    fun export_containsMetadataCanonicalUrlAndMarkdown() {
        val export = buildBriefingExport(sampleBriefing())

        assertTrue(export.startsWith("Titel: Titel mit Zeilenumbruch\n"))
        assertTrue(export.contains("Kanal: Testkanal\n"))
        assertTrue(export.contains("URL: https://www.youtube.com/watch?v=Rq5iOD-mcEI\n"))
        assertTrue(export.endsWith("# Kernaussage\n\nInhalt"))
        assertEquals(1, "URL:".toRegex().findAll(export).count())
    }

    @Test
    fun export_omitsChannelLineWhenChannelTitleIsEmptyOrBlank() {
        listOf("", "   ", "\n\t  ").forEach { blankChannel ->
            val export = buildBriefingExport(sampleBriefing(channelTitle = blankChannel))

            assertTrue(export.startsWith("Titel: Titel mit Zeilenumbruch\nURL: https://www.youtube.com/watch?v=Rq5iOD-mcEI\n"))
            assertFalse("Unexpected Kanal line for '$blankChannel': $export", export.contains("Kanal:"))
            assertTrue(export.endsWith("# Kernaussage\n\nInhalt"))
        }
    }
}
