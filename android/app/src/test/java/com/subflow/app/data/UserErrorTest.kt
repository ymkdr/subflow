package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class UserErrorTest {

    @Test
    fun outOfMemorySuggestsAction() {
        val message = UserError.messageFor(OutOfMemoryError())
        assertTrue(message.contains("内存不足"))
        assertTrue(message.contains("重试"))
    }

    @Test
    fun invalidKeyIsExplained() {
        val message = UserError.messageFor(IllegalStateException("HTTP 401：invalid key"))
        assertTrue(message.contains("Key"))
    }

    @Test
    fun rateLimitIsExplained() {
        assertTrue(UserError.messageFor(IllegalStateException("HTTP 429"))
            .contains("过于频繁"))
    }

    @Test
    fun networkFailureIsExplained() {
        assertTrue(UserError.messageFor(UnknownHostException("api.example.com"))
            .contains("网络"))
    }

    @Test
    fun missingAudioTrackIsExplained() {
        assertTrue(UserError.messageFor(IllegalArgumentException("这个文件没有可用的音轨"))
            .contains("没有可用的音轨"))
    }

    @Test
    fun unsupportedAudioCodecHasActionableMessage() {
        val message = UserError.messageFor(
            UnsupportedAudioFormatException("系统没有 audio/ac3 的音轨解码器"),
        )
        assertTrue(message.contains("不支持的编码"))
        assertTrue(message.contains("MP4"))
    }

    @Test
    fun unknownErrorKeepsOriginalText() {
        assertEquals("boom", UserError.messageFor(IllegalStateException("boom")))
    }

    @Test
    fun emptyErrorHasFallback() {
        assertEquals("生成失败，请重试。", UserError.messageFor(IllegalStateException()))
    }
}
