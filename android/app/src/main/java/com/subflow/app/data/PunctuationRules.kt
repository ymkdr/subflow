package com.subflow.app.data

/**
 * Sentence-boundary rules shared by cue building and segment merging.
 *
 * ASCII '.' is the one that needs care: a naive split turns "Mr. Smith"
 * into two sentences and cuts "3.5" in half. The guards here are
 * deliberately small and conservative — a missed split is cheaper than a
 * subtitle that ends mid-name or mid-number.
 */
internal object PunctuationRules {

    private val terminal = setOf('。', '！', '？', '!', '?', '；', ';', '…')

    /** Common abbreviations that end in a period but not a sentence. */
    private val abbreviations = setOf(
        "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st", "vs",
        "etc", "e.g", "i.e", "u.s", "a.m", "p.m", "no", "fig",
        "inc", "ltd", "co", "dept", "est", "approx", "min", "max",
    )

    fun isSentenceEnd(text: String, index: Int): Boolean {
        if (index !in text.indices) return false
        val char = text[index]
        if (char in terminal) return true
        if (char != '.') return false

        // A decimal or a domain name continues immediately after the dot.
        if (index + 1 < text.length && !text[index + 1].isWhitespace()) return false

        // Do not end in the middle of an ellipsis: only its last dot counts.
        var next = index + 1
        while (next < text.length && text[next].isWhitespace()) next++
        if (next < text.length && text[next] == '.') return false

        val start = text.lastIndexOf(' ', index).let { if (it < 0) 0 else it + 1 }
        val token = text.substring(start, index)
            .trim { !it.isLetterOrDigit() && it != '.' }
            .lowercase()
        if (token.isEmpty()) return true
        // Initials: "J. Smith", "U.S.".
        if (token.length == 1 && token[0].isLetter()) return false
        if (token in abbreviations) return false
        return true
    }

    fun endsSentence(text: String): Boolean {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return false
        return isSentenceEnd(trimmed, trimmed.lastIndex)
    }
}
