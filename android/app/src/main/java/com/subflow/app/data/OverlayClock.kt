package com.subflow.app.data

/**
 * Playback clock of the system overlay.
 *
 * The overlay does not own the video: the video plays in another app, so there
 * is no player position to read. The clock is anchored once ("this is 0:00")
 * and then driven by elapsedRealtime, which keeps counting while the device is
 * awake. It can be paused and resumed so a paused video does not run ahead of
 * the subtitles.
 *
 * Pure data + pure functions so it is unit-testable on the JVM.
 */
data class OverlayClockState(
    val positionMs: Long = 0L,
    /** SystemClock.elapsedRealtime() at the moment [positionMs] was true. */
    val anchorRealtimeMs: Long = 0L,
    val playing: Boolean = false,
) {
    fun positionAt(nowRealtimeMs: Long): Long {
        if (!playing) return positionMs.coerceAtLeast(0L)
        val delta = (nowRealtimeMs - anchorRealtimeMs).coerceAtLeast(0L)
        return (positionMs + delta).coerceAtLeast(0L)
    }

    fun play(nowRealtimeMs: Long): OverlayClockState {
        if (playing) return this
        return copy(anchorRealtimeMs = nowRealtimeMs, playing = true)
    }

    fun pause(nowRealtimeMs: Long): OverlayClockState {
        if (!playing) return this
        return copy(positionMs = positionAt(nowRealtimeMs), playing = false)
    }

    fun seekTo(targetMs: Long, nowRealtimeMs: Long): OverlayClockState {
        return copy(
            positionMs = targetMs.coerceAtLeast(0L),
            anchorRealtimeMs = nowRealtimeMs,
        )
    }

    fun nudge(deltaMs: Long, nowRealtimeMs: Long): OverlayClockState {
        return seekTo(positionAt(nowRealtimeMs) + deltaMs, nowRealtimeMs)
    }
}

/** Maps the overlay clock onto subtitle cues, with the user delay applied. */
object OverlaySync {

    /**
     * Positive [delayMs] means "show the subtitle later": we look up a position
     * that is [delayMs] ahead of the clock, matching the player's offset
     * convention (position + offset).
     */
    fun lookupPosition(clockMs: Long, delayMs: Long): Long =
        (clockMs + delayMs).coerceAtLeast(0L)

    fun cueAt(cues: List<SubtitleCue>, clockMs: Long, delayMs: Long): SubtitleCue? {
        if (cues.isEmpty()) return null
        return SubtitleParser.findCue(cues, lookupPosition(clockMs, delayMs))
    }
}
