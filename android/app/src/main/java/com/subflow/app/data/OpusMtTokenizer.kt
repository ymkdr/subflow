package com.subflow.app.data

import org.json.JSONObject
import java.text.Normalizer

/**
 * SentencePiece-style tokenizer for the OPUS-MT models, driven by the
 * tokenizer.json that ships with them. Kept dependency-free (org.json is part
 * of Android) so it can be unit tested on the JVM.
 *
 * Encoding mirrors SentencePiece: NFKC normalise, turn spaces into the
 * metaspace marker (▁), prepend one, then pick the highest-scoring piece
 * sequence (Unigram / Viterbi).
 */
class OpusMtTokenizer private constructor(
    private val pieces: Array<String>,
    private val pieceIds: Map<String, Int>,
    private val scores: FloatArray,
    private val maxPieceLength: Int,
    val unkId: Int,
    val eosId: Int,
) {

    fun encode(text: String): IntArray {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return IntArray(0)
        val n = normalized.length
        val best = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        val back = IntArray(n + 1) { -1 }
        val backId = IntArray(n + 1) { -1 }
        best[0] = 0f
        for (i in 0 until n) {
            if (best[i] == Float.NEGATIVE_INFINITY) continue
            val limit = minOf(maxPieceLength, n - i)
            for (length in 1..limit) {
                val piece = normalized.substring(i, i + length)
                val id = pieceIds[piece] ?: continue
                val candidate = best[i] + scores[id]
                val end = i + length
                if (candidate > best[end]) {
                    best[end] = candidate
                    back[end] = i
                    backId[end] = id
                }
            }
        }
        val out = ArrayList<Int>()
        var pos = n
        while (pos > 0) {
            val start = back[pos]
            if (start < 0) {
                // Unknown character: emit unk and walk back one code point.
                out.add(unkId)
                pos -= 1
            } else {
                out.add(backId[pos])
                pos = start
            }
        }
        out.reverse()
        return out.toIntArray()
    }

    fun decode(ids: IntArray): String {
        val builder = StringBuilder()
        for (id in ids) {
            if (id == eosId || id == unkId || id < 0 || id >= pieces.size) continue
            builder.append(pieces[id])
        }
        return builder.toString()
            .replace('\u2581', ' ')
            .trim()
    }

    private fun normalize(text: String): String {
        var s = Normalizer.normalize(text, Normalizer.Form.NFKC)
        s = s.replace(Regex("[\\u0000-\\u001f\\u007f]"), "")
        s = s.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return ""
        return ("\u2581" + s.replace(" ", "\u2581"))
    }

    companion object {
        fun fromJson(json: String): OpusMtTokenizer {
            val root = JSONObject(json)
            val vocab = root.getJSONObject("model").getJSONArray("vocab")
            val pieces = arrayOfNulls<String>(vocab.length())
            val scores = FloatArray(vocab.length())
            val ids = HashMap<String, Int>(vocab.length() * 2)
            var maxLen = 0
            for (i in 0 until vocab.length()) {
                val entry = vocab.getJSONArray(i)
                val piece = entry.getString(0)
                pieces[i] = piece
                scores[i] = entry.getDouble(1).toFloat()
                // Keep the first occurrence: special tokens are declared first.
                ids.putIfAbsent(piece, i)
                if (piece.length > maxLen) maxLen = piece.length
            }
            var unk = 1
            var eos = 0
            val added = root.optJSONArray("added_tokens")
            if (added != null) {
                for (i in 0 until added.length()) {
                    val token = added.getJSONObject(i)
                    when (token.optString("content")) {
                        "<unk>" -> unk = token.optInt("id", unk)
                        "</s>" -> eos = token.optInt("id", eos)
                    }
                }
            }
            return OpusMtTokenizer(
                pieces = pieces.map { it ?: "" }.toTypedArray(),
                pieceIds = ids,
                scores = scores,
                maxPieceLength = maxLen.coerceAtMost(32),
                unkId = unk,
                eosId = eos,
            )
        }
    }
}
