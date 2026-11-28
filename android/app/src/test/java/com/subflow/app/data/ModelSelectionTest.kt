package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelSelectionTest {

    @Test
    fun chineseUsesTheSmallChineseModel() {
        assertEquals(ModelCatalog.PARAFORMER_ZH, ModelSelection.specFor(AsrLanguage.ZH))
    }

    @Test
    fun otherLanguagesUseTheMultilingualModel() {
        assertEquals(ModelCatalog.SENSEVOICE_SMALL, ModelSelection.specFor(AsrLanguage.JA))
        assertEquals(ModelCatalog.SENSEVOICE_SMALL, ModelSelection.specFor(AsrLanguage.EN))
        // Auto needs language detection, which the Chinese model cannot do.
        assertEquals(ModelCatalog.SENSEVOICE_SMALL, ModelSelection.specFor(AsrLanguage.AUTO))
    }

    @Test
    fun chineseFallsBackToSenseVoiceWhenOnlyItIsAvailable() {
        val onlySenseVoice: (ModelSpec) -> Boolean = { it == ModelCatalog.SENSEVOICE_SMALL }
        assertEquals(ModelCatalog.SENSEVOICE_SMALL, ModelSelection.resolve(AsrLanguage.ZH, onlySenseVoice))
    }

    @Test
    fun chinesePrefersParaformerWhenAvailable() {
        val both: (ModelSpec) -> Boolean = { true }
        assertEquals(ModelCatalog.PARAFORMER_ZH, ModelSelection.resolve(AsrLanguage.ZH, both))
    }

    @Test
    fun japaneseAlwaysUsesSenseVoice() {
        val neither: (ModelSpec) -> Boolean = { false }
        assertEquals(ModelCatalog.SENSEVOICE_SMALL, ModelSelection.resolve(AsrLanguage.JA, neither))
        assertEquals(ModelCatalog.SENSEVOICE_SMALL, ModelSelection.resolve(AsrLanguage.JA, { true }))
    }

    @Test
    fun hintsMatchTheModel() {
        assertEquals("中文模型 · 约 78 MB", ModelSelection.sizeHint(AsrLanguage.ZH))
        assertEquals("多语言模型 · 约 228 MB", ModelSelection.sizeHint(AsrLanguage.JA))
    }
}

class TranslationMergerTest {

    @Test
    fun keepsSourceWhenTranslationIsMissing() {
        val cues = listOf(
            SubtitleCue(0, 1000, "one"),
            SubtitleCue(1000, 2000, "two"),
            SubtitleCue(2000, 3000, "three"),
        )
        val result = TranslationResult(
            translations = listOf("一", null, "  "),
            failedBatches = 1,
            totalTokens = 10,
        )
        val merged = TranslationMerger.merge(cues, result)
        assertEquals("一", merged[0].translation)
        assertEquals(null, merged[1].translation)
        assertEquals("three", merged[2].text)
        assertEquals(null, merged[2].translation)
    }

    @Test
    fun keepsTimingAndSourceText() {
        val cues = listOf(SubtitleCue(500, 1500, "こんにちは"))
        val merged = TranslationMerger.merge(cues, TranslationResult(listOf("你好"), 0, 0))
        assertEquals(500L, merged[0].startMs)
        assertEquals(1500L, merged[0].endMs)
        assertEquals("こんにちは", merged[0].text)
    }
}
