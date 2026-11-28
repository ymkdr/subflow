package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageDetectorTest {

    @Test
    fun detectsEnglish() {
        assertEquals(AsrLanguage.EN, LanguageDetector.detect("Hello, this is a test."))
    }

    @Test
    fun detectsChinese() {
        assertEquals(AsrLanguage.ZH, LanguageDetector.detect("对我做了介绍啊那么我想说的是呢"))
    }

    @Test
    fun detectsJapaneseBeforeChinese() {
        assertEquals(AsrLanguage.JA, LanguageDetector.detect("これはテストです"))
    }

    @Test
    fun detectsKorean() {
        assertEquals(AsrLanguage.KO, LanguageDetector.detect("안녕하세요 테스트입니다"))
    }

    @Test
    fun chineseWithSomeLatinStaysChinese() {
        assertEquals(AsrLanguage.ZH, LanguageDetector.detect("我们用 WiFi 测试"))
    }

    @Test
    fun blankTextIsUnknown() {
        assertNull(LanguageDetector.detect("   "))
        assertNull(LanguageDetector.detect("123 456"))
    }
}
