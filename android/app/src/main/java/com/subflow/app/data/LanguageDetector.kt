package com.subflow.app.data

/**
 * Script-based language guess, used when the engine does not report one.
 *
 * SenseVoice exposes the detected language through its C++ API, but the
 * sherpa-onnx Android binding we use returns an empty lang field, so the app
 * falls back to this. It distinguishes writing systems, not dialects:
 * zh/ja/ko/en only, and Cantonese is reported as Chinese.
 */
object LanguageDetector {

    fun detect(text: String): AsrLanguage? {
        if (text.isBlank()) return null
        var hangul = 0
        var kana = 0
        var han = 0
        var latin = 0
        for (char in text) {
            when {
                char in '\uac00'..'\ud7af' -> hangul++
                char in '\u3040'..'\u30ff' -> kana++
                char in '\u3400'..'\u4dbf' || char in '\u4e00'..'\u9fff' -> han++
                char in 'a'..'z' || char in 'A'..'Z' -> latin++
            }
        }
        if (hangul > 0 && hangul >= kana) return AsrLanguage.KO
        if (kana > 0) return AsrLanguage.JA
        if (han > 0 && han >= latin) return AsrLanguage.ZH
        if (latin > 0) return AsrLanguage.EN
        return null
    }
}
