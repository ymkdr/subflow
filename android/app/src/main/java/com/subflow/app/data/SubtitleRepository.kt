package com.subflow.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

data class LoadedSubtitle(
    val name: String,
    val cues: List<SubtitleCue>,
)

object SubtitleRepository {

    fun displayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        // A MediaStore URI without read permission falls back to a numeric id;
        // showing "1000003382" as the video title is worse than a generic label.
        val segment = uri.lastPathSegment
        if (segment.isNullOrBlank() || segment.all { it.isDigit() }) return null
        return segment
    }

    fun load(context: Context, uri: Uri): Result<LoadedSubtitle> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法打开字幕文件")
        val text = SubtitleTextDecoder.decode(bytes)
        val cues = SubtitleParser.parse(text)
        require(cues.isNotEmpty()) { "没有解析到有效字幕，请确认是 SRT、ASS/SSA 或 VTT 文件" }
        LoadedSubtitle(
            name = displayName(context, uri) ?: "字幕",
            cues = cues,
        )
    }

}
