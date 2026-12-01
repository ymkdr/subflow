package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCommandTest {

    @Test
    fun buildsMono16kExtractionCommand() {
        val command = FfmpegCommand.build("/data/in.mp4", "/data/out.wav")
        assertTrue(command.contains("-vn"))
        assertTrue(command.contains("-ac 1"))
        assertTrue(command.contains("-ar 16000"))
        assertTrue(command.contains("-f wav"))
        assertTrue(command.contains("\"/data/in.mp4\""))
        assertTrue(command.contains("\"/data/out.wav\""))
    }

    @Test
    fun quotesPathsWithSpacesAndQuotes() {
        assertEquals("\"a b.mp4\"", FfmpegCommand.quote("a b.mp4"))
        assertEquals("\"a\\\"b\"", FfmpegCommand.quote("a\"b"))
    }
}
