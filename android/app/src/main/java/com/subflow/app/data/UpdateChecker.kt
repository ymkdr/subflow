package com.subflow.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Newer release published in the repository's version.json. */
data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val url: String,
    val notes: String,
)

/**
 * Update check against a static JSON file in the repository.
 *
 * There is no server: version.json is published with each release, and the
 * app only compares versionCode. Failures are silent — an offline app must
 * still open normally.
 */
object UpdateChecker {

    /**
     * Mirrors of the same version.json, tried in order.
     *
     * GitHub Pages updates within a minute of a push and is usually reachable
     * from mainland China; jsDelivr caches branch URLs for hours but is a
     * useful fallback; raw.githubusercontent.com is often blocked there.
     */
    private val MANIFEST_URLS = listOf(
        "https://ymkdr.github.io/subflow/version.json",
        "https://cdn.jsdelivr.net/gh/ymkdr/subflow@main/version.json",
        "https://raw.githubusercontent.com/ymkdr/subflow/main/version.json",
    )

    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val text = fetchFirst() ?: return@runCatching null
            @Suppress("DEPRECATION")
            val current = context.packageManager
                .getPackageInfo(context.packageName, 0)
                .versionCode
            val info = parseManifest(text, current)
            android.util.Log.i(
                "SubFlowUpdate",
                "manifest ok current=" + current + " update=" + (info != null),
            )
            info
        }.onFailure { error ->
            android.util.Log.w("SubFlowUpdate", "check failed: " + error.message)
        }.getOrNull()
    }

    private fun fetchFirst(): String? {
        for (url in MANIFEST_URLS) {
            val body = runCatching {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    setRequestProperty("User-Agent", "SubFlow")
                }
                try {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
            if (!body.isNullOrBlank()) {
                android.util.Log.i("SubFlowUpdate", "manifest from " + url)
                return body
            }
        }
        return null
    }

    /** Pure parsing so the comparison can be unit tested without networking. */
    internal fun parseManifest(json: String, currentVersionCode: Int): UpdateInfo? {
        val obj = JSONObject(json)
        val available = obj.optInt("versionCode", 0)
        if (available <= currentVersionCode) return null
        val url = obj.optString("url", "")
        if (url.isBlank()) return null
        return UpdateInfo(
            versionName = obj.optString("versionName", "新版本"),
            versionCode = available,
            url = url,
            notes = obj.optString("notes", ""),
        )
    }
}
