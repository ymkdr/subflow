package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SF-403: the overlay clock is the only timing source, so its maths must be exact. */
class OverlayClockTest {

    @Test
    fun pausedClockDoesNotAdvance() {
        val clock = OverlayClockState(positionMs = 1_000, anchorRealtimeMs = 10_000, playing = false)
        assertEquals(1_000, clock.positionAt(99_999))
    }

    @Test
    fun playingClockFollowsElapsedRealtime() {
        val clock = OverlayClockState(positionMs = 500, anchorRealtimeMs = 10_000, playing = true)
        assertEquals(500, clock.positionAt(10_000))
        assertEquals(1_500, clock.positionAt(11_000))
        // 80 ms frames must not accumulate rounding drift.
        assertEquals(1_580, clock.positionAt(11_080))
    }

    @Test
    fun pauseFreezesTheCurrentPosition() {
        val clock = OverlayClockState(positionMs = 0, anchorRealtimeMs = 1_000, playing = true)
        val paused = clock.pause(4_000)
        assertEquals(3_000, paused.positionMs)
        assertEquals(false, paused.playing)
        assertEquals(3_000, paused.positionAt(50_000))
    }

    @Test
    fun resumeContinuesFromPausedPosition() {
        val paused = OverlayClockState(positionMs = 3_000, anchorRealtimeMs = 0, playing = false)
        val resumed = paused.play(8_000)
        assertTrue(resumed.playing)
        assertEquals(3_000, resumed.positionAt(8_000))
        assertEquals(4_000, resumed.positionAt(9_000))
    }

    @Test
    fun playIsIdempotent() {
        val playing = OverlayClockState(0, 1_000, true)
        assertEquals(playing, playing.play(9_000))
    }

    @Test
    fun seekWhilePlayingReanchorsWithoutStopping() {
        val clock = OverlayClockState(positionMs = 0, anchorRealtimeMs = 1_000, playing = true)
        val seeked = clock.seekTo(60_000, 5_000)
        assertTrue(seeked.playing)
        assertEquals(60_000, seeked.positionAt(5_000))
        assertEquals(61_500, seeked.positionAt(6_500))
    }

    @Test
    fun negativeSeekAndNudgeClampToZero() {
        val clock = OverlayClockState(positionMs = 100, anchorRealtimeMs = 0, playing = false)
        assertEquals(0, clock.nudge(-5_000, 0).positionMs)
        assertEquals(0, clock.seekTo(-1, 0).positionMs)
    }

    @Test
    fun cueLookupUsesClockPlusDelay() {
        val cues = listOf(
            SubtitleCue(startMs = 0, endMs = 1_000, text = "one"),
            SubtitleCue(startMs = 2_000, endMs = 3_000, text = "two"),
        )
        assertEquals("one", OverlaySync.cueAt(cues, 500, 0)?.text)
        assertEquals("two", OverlaySync.cueAt(cues, 1_500, 500)?.text)
        // A negative delay looks earlier: at 2.4 s with -500 ms we are in cue one.
        assertEquals("one", OverlaySync.cueAt(cues, 900, -500)?.text)
    }

    @Test
    fun cueLookupReturnsNullInGaps() {
        val cues = listOf(SubtitleCue(startMs = 0, endMs = 1_000, text = "one"))
        assertNull(OverlaySync.cueAt(cues, 1_500, 0))
        assertNull(OverlaySync.cueAt(emptyList(), 0, 0))
    }

    @Test
    fun lookupPositionNeverGoesNegative() {
        assertEquals(0, OverlaySync.lookupPosition(100, -5_000))
    }
}
