package dev.moddeck.features.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeminiClientTest {
    @Test
    fun picksTheNewestProModel() {
        val ids = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-3-pro-preview", "gemini-3-flash-preview", "gemini-2.0-flash-lite")
        assertEquals("gemini-3-pro-preview", GeminiClient.best(ids))
    }

    @Test
    fun prefersStableOverPreviewOfTheSameModel() {
        assertEquals("gemini-2.5-pro", GeminiClient.best(listOf("gemini-2.5-pro-preview-06-05", "gemini-2.5-pro")))
    }

    @Test
    fun ranksProAboveFlashOfTheSameVersion() {
        assertEquals("gemini-3.1-pro", GeminiClient.best(listOf("gemini-3.1-flash-lite", "gemini-3.1-flash", "gemini-3.1-pro")))
    }

    @Test
    fun prefersGooglesNewestProName() {
        assertEquals("gemini-pro-latest", GeminiClient.best(listOf("gemini-3.8-flash", "gemini-3.1-pro-preview", "gemini-pro-latest")))
    }

    @Test
    fun ignoresNamesItCantPlace() {
        assertNull(GeminiClient.best(listOf("gemini-flash-latest", "text-bison")))
    }
}
