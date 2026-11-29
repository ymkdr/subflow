package com.subflow.app.data

/**
 * Keeps manual edits for the current session, keyed by video URI.
 *
 * Generated cues live only in navigation state; without this, opening the
 * player again after going Home reverted every edit. The source list is kept
 * as a fingerprint so a newly generated/imported subtitle does not inherit
 * edits from the previous one.
 */
object SubtitleEditStore {

    private data class Entry(val source: List<SubtitleCue>, val edited: List<SubtitleCue>)

    private val entries = mutableMapOf<String, Entry>()

    fun editedFor(videoKey: String, source: List<SubtitleCue>): List<SubtitleCue>? {
        val entry = entries[videoKey] ?: return null
        return if (entry.source == source) entry.edited else null
    }

    fun save(videoKey: String, source: List<SubtitleCue>, edited: List<SubtitleCue>) {
        entries[videoKey] = Entry(source, edited)
    }

    fun clear(videoKey: String) {
        entries.remove(videoKey)
    }
}
