package com.subflow.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A single source → target name/term, used to keep translations consistent. */
data class GlossaryTerm(val source: String, val target: String)

/**
 * User-maintained glossary (SF-303). Stored locally as JSON in SharedPreferences;
 * never uploaded except as part of the translation prompt.
 */
class GlossaryStore(context: Context) {

    private val prefs = context.getSharedPreferences("subflow_glossary", Context.MODE_PRIVATE)

    fun terms(): List<GlossaryTerm> = decode(prefs.getString(KEY, "[]"))

    fun save(terms: List<GlossaryTerm>) {
        prefs.edit().putString(KEY, encode(terms)).apply()
    }

    companion object {
        private const val KEY = "terms"

        fun encode(terms: List<GlossaryTerm>): String {
            val array = JSONArray()
            terms.forEach { term ->
                array.put(
                    JSONObject()
                        .put("source", term.source)
                        .put("target", term.target),
                )
            }
            return array.toString()
        }

        fun decode(raw: String?): List<GlossaryTerm> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val source = item.optString("source").trim()
                    val target = item.optString("target").trim()
                    if (source.isEmpty() || target.isEmpty()) null
                    else GlossaryTerm(source, target)
                }.distinctBy { it.source.lowercase() }
            }.getOrDefault(emptyList())
        }
    }
}
