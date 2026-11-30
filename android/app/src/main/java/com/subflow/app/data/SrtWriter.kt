package com.subflow.app.data

import java.io.OutputStream
import java.util.Locale

object SrtWriter {

    fun write(
        cues: List<SubtitleCue>,
        output: OutputStream,
        mode: SubtitleDisplayMode = SubtitleDisplayMode.TRANSLATION,
    ) {
        val text = buildString {
            cues.forEachIndexed { index, cue ->
                append(index + 1)
                append('\n')
                append(formatTime(cue.startMs))
                append(" --> ")
                append(formatTime(cue.endMs))
                append('\n')
                append(cue.displayText(mode))
                append("\n\n")
            }
        }
        output.write(text.toByteArray(Charsets.UTF_8))
        output.flush()
    }

    fun suggestedName(
        videoName: String,
        mode: SubtitleDisplayMode = SubtitleDisplayMode.TRANSLATION,
    ): String {
        val stem = videoName.substringBeforeLast('.', videoName)
        val suffix = when (mode) {
            SubtitleDisplayMode.SOURCE -> ".orig"
            SubtitleDisplayMode.TRANSLATION -> ".zh"
            SubtitleDisplayMode.BILINGUAL -> ".bilingual"
        }
        return stem + suffix + ".srt"
    }

    private fun formatTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0)
        val totalSeconds = safe / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val millis = safe % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
