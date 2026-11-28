package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DeepSeekTranslatorTest {

    @Test
    fun parsesPlainJson() {
        val content = "{\"translations\":[{\"id\":0,\"zh\":\"你好\"},{\"id\":1,\"zh\":\"世界\"}]}"
        val map = DeepSeekTranslator.parseTranslations(content)
        assertEquals("你好", map[0])
        assertEquals("世界", map[1])
    }

    @Test
    fun parsesFencedJsonWithNoise() {
        val content = "\u0060\u0060\u0060json\n" +
            "{\"translations\":[{\"id\":2,\"zh\":\"第三条\"}]}\n" +
            "\u0060\u0060\u0060"
        val map = DeepSeekTranslator.parseTranslations(content)
        assertEquals("第三条", map[2])
    }
}
