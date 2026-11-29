package com.subflow.app.data

import org.json.JSONObject

/**
 * Built-in glossary candidate extraction (SF-303, redesigned).
 *
 * The user should not maintain a name list before translating. This finds the
 * phrases that *look* like proper nouns, asks the translation model for one
 * Chinese rendering, then pins that rendering in every translation batch.
 *
 * Conservative on purpose: a missed name is cheaper than pinning a common
 * word to a wrong translation.
 */
object AutoGlossary {

    private val katakana = Regex("[ァ-ヺー]{2,}")
    private val latin = Regex("\\b[A-Z][a-zA-Z'’-]{1,}\\b")

    private val stopWords = setOf(
        "The", "This", "That", "These", "Those", "And", "But", "You", "Your",
        "I", "We", "They", "He", "She", "It", "In", "On", "At", "For",
        "With", "Of", "To", "A", "An", "As", "If", "So", "My", "His",
        "Her", "Our", "Their", "Is", "Are", "Was", "Were", "Be", "Been",
        "Have", "Has", "Had", "Do", "Does", "Did", "Not", "No", "Yes",
        "Enemy", "Triple", "Kill", "Aced", "Slain", "Unstoppable",
    )

    fun candidates(texts: List<String>): List<String> {
        if (texts.isEmpty()) return emptyList()
        val counts = linkedMapOf<String, Int>()
        for (text in texts) {
            for (match in katakana.findAll(text)) {
                val term = match.value
                if (term.length in 2..24) counts[term] = (counts[term] ?: 0) + 1
            }
            for (match in latin.findAll(text)) {
                val term = match.value
                if (term in stopWords) continue
                if (term.length in 2..24) counts[term] = (counts[term] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .take(24)
    }

    fun parseTerms(content: String): List<GlossaryTerm> {
        var text = content.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start >= 0 && end > start) text = text.substring(start, end + 1)
        val root = JSONObject(text)
        val array = root.optJSONArray("terms") ?: return emptyList()
        val terms = mutableListOf<GlossaryTerm>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val source = item.optString("source").trim()
            val target = item.optString("target").trim()
            if (source.isNotEmpty() && target.isNotEmpty()) {
                terms += GlossaryTerm(source, target)
            }
        }
        return terms.distinctBy { it.source.lowercase() }
    }
}
