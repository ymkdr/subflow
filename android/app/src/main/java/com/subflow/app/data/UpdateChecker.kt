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

    // Point this at wherever version.json is published (raw GitHub works).
    private const val MANIFEST_URL =
        "https://raw.githubusercontent.com/ymkdr/subflow/main/version.json"

    suspend fun check(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(MANIFEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "SubFlow")
            }
            val text = try {
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
            @Suppress("DEPRECATION")
            val current = context.packageManager
                .getPackageInfo(context.packageName, 0)
                .versionCode
            parseManifest(text, current)
        }.getOrNull()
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
