package dev.moddeck.features.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Test

class GeminiModelsTest {
    // The text models a free key listed in December 2026.
    private val available = listOf(
        "gemini-pro-latest", "gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.6-flash", "gemini-3.5-flash",
        "gemini-3.5-flash-lite", "gemini-3.1-pro-preview", "gemini-3.1-flash-lite", "gemini-3-flash-preview",
        "gemini-3.1-flash-lite-preview", "gemini-2.5-pro", "gemini-2.5-flash", "gemini-2.5-flash-lite",
        "gemini-flash-latest", "gemini-flash-lite-latest", "gemma-4-31b-it", "gemma-4-26b-a4b-it", "gemma-3n-e4b-it",
    )

    @Test
    fun triesTheChosenModelThenFlashThenFlashLiteThenGemma() {
        assertEquals(
            listOf(
                "gemini-pro-latest",
                "gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.6-flash", "gemini-3.5-flash", "gemini-3-flash-preview", "gemini-2.5-flash",
                "gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.1-flash-lite-preview", "gemini-2.5-flash-lite",
                "gemma-4-31b-it", "gemma-4-26b-a4b-it",
            ),
            GeminiModels.chain("gemini-pro-latest", available),
        )
    }

    @Test
    fun doesNotRepeatTheChosenModel() {
        val chain = GeminiModels.chain("gemini-3.6-flash", available)
        assertEquals("gemini-3.6-flash", chain.first())
        assertEquals(1, chain.count { it == "gemini-3.6-flash" })
    }

    @Test
    fun namesModelsForPeople() {
        assertEquals("Gemini 3.6 Flash", GeminiModels.name("gemini-3.6-flash"))
        assertEquals("Gemini 3.1 Flash-Lite", GeminiModels.name("gemini-3.1-flash-lite"))
        assertEquals("Gemini 3 Flash Preview", GeminiModels.name("gemini-3-flash-preview"))
        assertEquals("Gemma 4 31B", GeminiModels.name("gemma-4-31b-it"))
    }
}
