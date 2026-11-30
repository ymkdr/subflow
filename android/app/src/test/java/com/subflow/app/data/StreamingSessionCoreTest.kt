package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SF-402: the streaming session logic must be testable without native code. */
class StreamingSessionCoreTest {

    private class FakePort : StreamingRecognizerPort {
        var textValue = ""
        var endpoint = false
        var accepted = 0L
        var resets = 0
        var released = false

        override fun accept(samples: FloatArray, sampleRate: Int) {
            accepted += samples.size
        }

        override fun decodeWhileReady() = Unit

        override fun text(): String = textValue

        override fun isEndpoint(): Boolean = endpoint

        override fun reset() {
            resets += 1
            textValue = ""
            endpoint = false
        }

        override fun release() {
            released = true
        }
    }

    private fun samples(count: Int): FloatArray = FloatArray(count) { 0.01f }

    @Test
    fun partialIsEmittedOnlyWhenTextChanges() {
        val port = FakePort()
        val session = StreamingSessionCore(port)
        port.textValue = "你好"
        val first = session.accept(samples(1_600))
        assertEquals(1, first.size)
        assertEquals("你好", first[0].text)
        assertFalse(first[0].isFinal)
        assertEquals(0L, first[0].startMs)
        assertEquals(100L, first[0].endMs)

        // Same text again: no duplicate update.
        assertTrue(session.accept(samples(1_600)).isEmpty())
    }

    @Test
    fun endpointCommitsSegmentAndStartsANewTimeline() {
        val port = FakePort()
        val session = StreamingSessionCore(port)
        port.textValue = "第一句"
        session.accept(samples(16_000))
        port.endpoint = true
        val finals = session.accept(samples(16_000))
        assertEquals(1, finals.size)
        assertTrue(finals[0].isFinal)
        assertEquals("第一句", finals[0].text)
        assertEquals(0L, finals[0].startMs)
        assertEquals(2_000L, finals[0].endMs)
        assertEquals(1, port.resets)

        port.textValue = "第二句"
        val next = session.accept(samples(16_000))
        assertEquals(1, next.size)
        assertEquals(2_000L, next[0].startMs)
        assertEquals(3_000L, next[0].endMs)
    }

    @Test
    fun longSpeechIsForceFinalizedAtTheLimit() {
        val port = FakePort()
        val session = StreamingSessionCore(
            port,
            assembler = StreamingSegmentAssembler(maxSegmentMs = 1_000L),
        )
        port.textValue = "一直说"
        assertTrue(session.accept(samples(8_000)).first().isFinal.not())
        val updates = session.accept(samples(8_000))
        assertEquals(1, updates.size)
        assertTrue(updates[0].isFinal)
        assertEquals(1_000L, updates[0].endMs)
    }

    @Test
    fun blankTextDoesNotProduceUpdates() {
        val port = FakePort()
        val session = StreamingSessionCore(port)
        assertTrue(session.accept(samples(16_000)).isEmpty())
    }

    @Test
    fun emptyChunkIsIgnored() {
        val port = FakePort()
        val session = StreamingSessionCore(port)
        assertTrue(session.accept(FloatArray(0)).isEmpty())
        assertEquals(0L, port.accepted)
    }

    @Test
    fun closeReleasesThePort() {
        val port = FakePort()
        StreamingSessionCore(port).close()
        assertTrue(port.released)
    }

    @Test
    fun liveModelSelectionFollowsLanguage() {
        assertEquals(ModelCatalog.STREAMING_ZIPFORMER_ZH, LiveModelSelection.specFor(AsrLanguage.ZH))
        assertEquals(
            ModelCatalog.STREAMING_ZIPFORMER_MULTILINGUAL,
            LiveModelSelection.specFor(AsrLanguage.JA),
        )
        assertEquals(
            ModelCatalog.STREAMING_ZIPFORMER_MULTILINGUAL,
            LiveModelSelection.specFor(AsrLanguage.EN),
        )
        assertEquals(null, LiveModelSelection.specFor(AsrLanguage.AUTO))
        assertEquals(null, LiveModelSelection.specFor(AsrLanguage.KO))
    }

    @Test
    fun multilingualStreamingModelIsOptionalAndDownloadable() {
        val spec = ModelCatalog.STREAMING_ZIPFORMER_MULTILINGUAL
        assertEquals(5, spec.requiredFiles.size)
        assertEquals("bpe.model", spec.bpeVocabFile)
        assertEquals("bbpe", spec.modelingUnit)
        assertEquals("zipformer2", spec.onlineModelType)
        assertEquals("约 340 MB", spec.sizeLabel)
        assertTrue(spec.sources.values.all { it.first().startsWith("https://hf-mirror.com/") })
    }

    @Test
    fun streamingModelIsCataloguedForDownload() {
        val spec = ModelCatalog.STREAMING_ZIPFORMER_ZH
        assertEquals(ModelFamily.STREAMING_ZIPFORMER, spec.family)
        assertEquals(4, spec.requiredFiles.size)
        assertEquals(4, spec.sources.size)
        assertTrue(
            spec.sources.values.all { urls ->
                urls.size == 2 && urls.first().startsWith("https://hf-mirror.com/")
            },
        )
        assertTrue(spec.requiredFiles.all { it.expectedBytes > 0L })
        // Live captions must not be picked for batch generation.
        assertFalse(ModelSelection.specFor(AsrLanguage.ZH) == spec)
    }
}
