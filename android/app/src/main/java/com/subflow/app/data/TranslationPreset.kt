package com.subflow.app.data

/**
 * A translation service the user can pick. All of them speak the OpenAI
 * chat-completions protocol, so one client covers them: only the base URL and
 * the model name differ.
 */
data class TranslationPreset(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val defaultModel: String,
    val requiresKey: Boolean,
    val hint: String = "",
)

object TranslationPresets {

    const val CUSTOM_ID = "custom"

    val DEEPSEEK = TranslationPreset(
        id = "deepseek",
        displayName = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-flash",
        requiresKey = true,
        hint = "便宜、快，默认选它",
    )

    val OPENAI = TranslationPreset(
        id = "openai",
        displayName = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        requiresKey = true,
    )

    val DASHSCOPE = TranslationPreset(
        id = "dashscope",
        displayName = "通义千问",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        requiresKey = true,
    )

    val MOONSHOT = TranslationPreset(
        id = "moonshot",
        displayName = "Kimi",
        baseUrl = "https://api.moonshot.cn/v1",
        defaultModel = "moonshot-v1-8k",
        requiresKey = true,
    )

    val ZHIPU = TranslationPreset(
        id = "zhipu",
        displayName = "智谱 GLM",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        defaultModel = "glm-4-flash",
        requiresKey = true,
    )

    val OPENROUTER = TranslationPreset(
        id = "openrouter",
        displayName = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        requiresKey = true,
    )

    val OLLAMA = TranslationPreset(
        id = "ollama",
        displayName = "Ollama（本地）",
        baseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "qwen2.5:7b",
        requiresKey = false,
        hint = "手机和电脑要在同一 Wi-Fi，Ollama 需监听 0.0.0.0",
    )

    val CUSTOM = TranslationPreset(
        id = CUSTOM_ID,
        displayName = "自定义",
        baseUrl = "",
        defaultModel = "",
        requiresKey = false,
        hint = "填任意 OpenAI 兼容的 Base URL 与模型名",
    )

    val all = listOf(DEEPSEEK, OPENAI, DASHSCOPE, MOONSHOT, ZHIPU, OPENROUTER, OLLAMA, CUSTOM)

    val default: TranslationPreset get() = DEEPSEEK

    fun byId(id: String): TranslationPreset = all.firstOrNull { it.id == id } ?: DEEPSEEK

    /** Appends /chat/completions unless the user already typed a full endpoint. */
    fun endpointFor(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith("/chat/completions")) trimmed else trimmed + "/chat/completions"
    }
}
