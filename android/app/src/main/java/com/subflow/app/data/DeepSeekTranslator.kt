package com.subflow.app.data

/**
 * Kept only as a compatibility shim while callers move to [TranslationClient].
 * New code must not use this: it is DeepSeek-only and hardcodes the endpoint.
 */
@Deprecated("Use TranslationClient with TranslationPresets")
object DeepSeekTranslator {
    fun parseTranslations(content: String): Map<Int, String> = TranslationParser.parse(content)
}
