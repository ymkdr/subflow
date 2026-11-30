package com.subflow.app.data

import java.io.FileNotFoundException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Turns internal failures into something a user can act on.
 *
 * Rule: every message answers "what happened" and "what can I do".
 * Raw exception text is only used when nothing better is known.
 */
object UserError {

    fun messageFor(throwable: Throwable): String {
        if (throwable is OutOfMemoryError) {
            return "内存不足：请关闭其他应用后重试；较长的视频建议先用中文模型或分段处理。"
        }
        if (throwable is SecurityException) {
            return "没有读取该文件的权限：请重新选择文件，或检查应用的媒体权限。"
        }
        if (throwable is FileNotFoundException) {
            return "找不到文件：它可能已被移动或删除，请重新选择。"
        }
        if (throwable is UnknownHostException || throwable is SocketTimeoutException) {
            return "网络连接失败：翻译需要联网，请检查网络后重试。"
        }
        if (throwable is AsrUnavailableException) {
            return throwable.message ?: "当前识别模型不可用，请重新选择语言或下载模型。"
        }
        if (throwable is UnsupportedAudioFormatException) {
            return "这个视频的音轨用了手机不支持的编码（常见于 AC-3 / DTS 的 MKV）。" +
                "可以先换成 H.264 + AAC 的 MP4，或等 FFmpeg 兜底（SF-405）。"
        }

        val raw = throwable.message.orEmpty()
        return when {
            raw.contains("HTTP 401") || raw.contains("HTTP 403") ->
                "翻译服务的 Key 无效或没有权限：请到设置里重新填写 API Key。"
            raw.contains("HTTP 429") ->
                "翻译服务提示请求过于频繁：请等一会儿再试。"
            raw.contains("HTTP 5") ->
                "翻译服务暂时不可用：稍后重试即可，字幕已保留原文。"
            raw.contains("没有可用的音轨") || raw.contains("没有音轨") ->
                "这个文件里没有可用的音轨，换一个视频试试。"
            raw.contains("缺少模型文件") || raw.contains("模型未安装") ->
                "识别模型还没装好：回到首页重新生成，按提示下载。"
            raw.contains("文件大小不符") || raw.contains("连接中断") ->
                "模型下载不完整：已自动清理，请重试下载。"
            raw.contains("timeout", ignoreCase = true) ->
                "操作超时：网络或设备繁忙，请重试。"
            raw.isNotBlank() -> raw
            else -> "生成失败，请重试。"
        }
    }
}
