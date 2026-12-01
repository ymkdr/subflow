package com.subflow.app.data

/** Pure command builder so the FFmpeg arguments can be unit tested on the JVM. */
internal object FfmpegCommand {
    fun build(inputPath: String, outputPath: String): String =
        "-y -hide_banner -loglevel error -i " + quote(inputPath) +
            " -vn -ac 1 -ar 16000 -acodec pcm_s16le -f wav " + quote(outputPath)

    fun quote(path: String): String {
        val escaped = path.replace("\\", "\\\\").replace("\"", "\\\"")
        return "\"" + escaped + "\""
    }
}
