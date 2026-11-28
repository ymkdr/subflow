package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrModelSpecTest {

    @Test
    fun catalogIdsAreUnique() {
        val ids = ModelCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun paraformerKeepsLegacyDirectorySoInstallsSurvive() {
        // 0.2.1 users already have files/models/paraformer; renaming it would
        // force a fresh 78 MB download.
        assertEquals("paraformer", ModelCatalog.PARAFORMER_ZH.dirName)
        assertEquals(ModelCatalog.default.id, ModelCatalog.PARAFORMER_ZH.id)
    }

    @Test
    fun catalogRegistersAMultilingualModel() {
        // The interface must be ready for en/ja even though D2 is what wires it.
        val multilingual = ModelCatalog.all.filter { AsrLanguage.EN in it.family.supportedLanguages }
        assertTrue(multilingual.isNotEmpty())
        assertTrue(multilingual.any { !it.available })
    }

    @Test
    fun autoFallsBackToDefaultWithoutDetection() {
        assertEquals(
            AsrLanguage.ZH,
            ModelCatalog.PARAFORMER_ZH.requireLanguage(AsrLanguage.AUTO),
        )
        assertEquals(
            AsrLanguage.AUTO,
            ModelCatalog.SENSEVOICE_SMALL.requireLanguage(AsrLanguage.AUTO),
        )
    }

    @Test
    fun explicitLanguageIsKeptWhenSupported() {
        assertEquals(
            AsrLanguage.EN,
            ModelCatalog.SENSEVOICE_SMALL.requireLanguage(AsrLanguage.EN),
        )
        assertEquals(
            AsrLanguage.ZH,
            ModelCatalog.PARAFORMER_ZH.requireLanguage(AsrLanguage.ZH),
        )
    }

    @Test(expected = AsrUnavailableException::class)
    fun unsupportedLanguageIsRejectedInsteadOfMisRecognized() {
        ModelCatalog.PARAFORMER_ZH.requireLanguage(AsrLanguage.EN)
    }

    @Test
    fun sherpaCodesMatchEachFamily() {
        assertEquals("zh", AsrLanguage.ZH.sherpaCodeFor(ModelFamily.SENSEVOICE))
        assertEquals("ja", AsrLanguage.JA.sherpaCodeFor(ModelFamily.SENSEVOICE))
        assertEquals("auto", AsrLanguage.AUTO.sherpaCodeFor(ModelFamily.SENSEVOICE))
        // Whisper uses an empty language to mean "detect".
        assertEquals("", AsrLanguage.AUTO.sherpaCodeFor(ModelFamily.WHISPER))
        assertEquals("en", AsrLanguage.EN.sherpaCodeFor(ModelFamily.WHISPER))
        // Paraformer has no language argument at all.
        assertEquals("", AsrLanguage.ZH.sherpaCodeFor(ModelFamily.PARAFORMER))
    }

    @Test
    fun resultLanguageMapsBackToEnum() {
        assertEquals(AsrLanguage.EN, AsrLanguage.fromSherpaCode("en"))
        assertEquals(AsrLanguage.JA, AsrLanguage.fromSherpaCode(" JA "))
        assertNull(AsrLanguage.fromSherpaCode(null))
        assertNull(AsrLanguage.fromSherpaCode(""))
    }

    @Test
    fun everySpecDeclaresFilesAndSize() {
        for (spec in ModelCatalog.all) {
            assertTrue(spec.id, spec.requiredFiles.isNotEmpty())
            assertTrue(spec.id, spec.requiredFiles.all { it.minBytes > 0 })
            assertTrue(spec.id, spec.sizeLabel.isNotBlank())
        }
    }

    @Test
    fun senseVoiceIsDownloadableAndAvailable() {
        val spec = ModelCatalog.SENSEVOICE_SMALL
        assertTrue(spec.available)
        assertTrue(spec.sources.keys.containsAll(spec.requiredFiles.map { it.name }))
        assertTrue(spec.requiredFiles.all { it.expectedBytes > 0L })
        assertTrue(spec.supportsLanguageDetection)
        assertTrue(AsrLanguage.JA in spec.family.supportedLanguages)
        assertEquals(AsrLanguage.AUTO, spec.defaultLanguage)
    }

    @Test
    fun lookupByIdFindsEverythingAndMissesUnknown() {
        for (spec in ModelCatalog.all) {
            assertNotNull(ModelCatalog.byId(spec.id))
        }
        assertNull(ModelCatalog.byId("does-not-exist"))
    }

    @Test
    fun segmentLanguageIsOptionalForBackwardCompatibility() {
        assertEquals(null, AsrSegment(0, 1000, "hi").lang)
    }
}
