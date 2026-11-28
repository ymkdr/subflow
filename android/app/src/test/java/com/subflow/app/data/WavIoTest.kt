package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class WavIoTest {

    @Test
    fun writesAndReadsMonoWav() {
        val file = File.createTempFile("subflow-test", ".wav")
        try {
            val writer = WavWriter(file, 16_000)
            writer.write(floatArrayOf(0f, 0.5f, -0.5f, 1f))
            writer.close()

            val reader = WavReader(file)
            assertEquals(16_000, reader.sampleRate)
            assertEquals(1, reader.channels)
            assertEquals(8L, reader.dataBytes)
            val samples = reader.read(0, 10)
            reader.close()
            assertEquals(4, samples.size)
            assertTrue(abs(samples[1] - 0.5f) < 0.001f)
            assertTrue(abs(samples[2] + 0.5f) < 0.001f)
        } finally {
            file.delete()
        }
    }

    @Test
    fun resamplerProducesExpectedLength() {
        val input = FloatArray(320) { it / 320f }
        val output = LinearResampler(32_000, 16_000).process(input)
        assertTrue(output.size in 158..162)
        assertTrue(output.all { it.isFinite() })
    }
}
