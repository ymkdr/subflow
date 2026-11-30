package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SF-403: overlay settings must survive restarts and bad JSON. */
class OverlayConfigTest {

    @Test
    fun roundTripKeepsEveryField() {
        val config = OverlayConfig(
            projectUri = "content://media/1",
            projectName = "第 3 集",
            displayMode = SubtitleDisplayMode.BILINGUAL,
            fontSizeSp = 26f,
            textAlpha = 0.8f,
            backgroundAlpha = 0.2f,
            widthFraction = 0.8f,
            xFraction = 0.1f,
            yFraction = 0.62f,
            delayMs = -750L,
        )
        assertEquals(config, OverlayConfig.decode(config.encode()))
    }

    @Test
    fun decodingGarbageFallsBackToDefaults() {
        assertEquals(OverlayConfig(), OverlayConfig.decode("not json"))
        assertEquals(OverlayConfig(), OverlayConfig.decode(""))
        assertEquals(OverlayConfig(), OverlayConfig.decode(null))
    }

    @Test
    fun unknownDisplayModeFallsBack() {
        val decoded = OverlayConfig.decode("{\"displayMode\":\"KARAOKE\"}")
        assertEquals(SubtitleDisplayMode.TRANSLATION, decoded.displayMode)
    }

    @Test
    fun outOfRangeValuesAreClamped() {
        val config = OverlayConfig(
            fontSizeSp = 400f,
            textAlpha = 9f,
            backgroundAlpha = -1f,
            widthFraction = 9f,
            xFraction = -2f,
            yFraction = 7f,
            delayMs = 900_000L,
        ).normalized()
        assertEquals(40f, config.fontSizeSp)
        assertEquals(1f, config.textAlpha)
        assertEquals(0f, config.backgroundAlpha)
        assertEquals(1f, config.widthFraction)
        assertEquals(0f, config.xFraction)
        assertEquals(1f, config.yFraction)
        assertEquals(30_000L, config.delayMs)
    }

    @Test
    fun encodeStoresClampedValues() {
        val decoded = OverlayConfig.decode(OverlayConfig(fontSizeSp = 999f).encode())
        assertEquals(40f, decoded.fontSizeSp)
    }

    @Test
    fun positionFractionsDefaultToBottomArea() {
        val config = OverlayConfig()
        assertTrue(config.yFraction > 0.5f)
        assertTrue(config.widthFraction > 0.5f)
        assertEquals(0L, config.delayMs)
    }
}
