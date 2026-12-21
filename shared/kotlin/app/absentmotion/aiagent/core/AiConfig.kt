package app.absentmotion.aiagent.core

import org.json.JSONObject

enum class AiProviderType(val label: String, val defaultEndpoint: String) {
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1/chat/completions"),
    NVIDIA("NVIDIA", "https://integrate.api.nvidia.com/v1/chat/completions"),
    XAI("xAI (Grok)", "https://api.x.ai/v1/chat/completions"),
    OPENAI_COMPATIBLE("OpenAI-compatible", "https://api.openai.com/v1/chat/completions");

    companion object {
        fun fromName(name: String?): AiProviderType = entries.firstOrNull { it.name == name } ?: OPENROUTER
    }
}

data class AiProviderConfig(
    val provider: AiProviderType = AiProviderType.OPENROUTER,
    val endpoint: String = provider.defaultEndpoint,
    val model: String = "",
    val apiKey: String = "",
    val temperature: Double = 0.2,
    val maxTokens: Int = 1200,
    val timeoutMs: Long = 60_000L,
) {
    fun normalized(): AiProviderConfig = copy(
        endpoint = endpoint.trim(),
        model = model.trim(),
        apiKey = apiKey.trim(),
        temperature = temperature.coerceIn(0.0, 2.0),
        maxTokens = maxTokens.coerceIn(64, 8192),
        timeoutMs = timeoutMs.coerceIn(5_000L, 180_000L),
    )

    fun isConfigured(): Boolean = endpoint.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()

    fun toJson(includeSecret: Boolean): JSONObject = JSONObject().apply {
        put("provider", provider.name)
        put("endpoint", endpoint)
        put("model", model)
        if (includeSecret) put("apiKey", apiKey)
        put("temperature", temperature)
        put("maxTokens", maxTokens)
        put("timeoutMs", timeoutMs)
    }

    fun redacted(): JSONObject = toJson(includeSecret = false).apply {
        put("hasApiKey", apiKey.isNotBlank())
    }

    companion object {
        fun fromJson(json: JSONObject, apiKey: String = ""): AiProviderConfig {
            val provider = AiProviderType.fromName(json.optString("provider"))
            return AiProviderConfig(
                provider = provider,
                endpoint = json.optString("endpoint", provider.defaultEndpoint),
                model = json.optString("model", ""),
                apiKey = apiKey,
                temperature = json.optDouble("temperature", 0.2),
                maxTokens = json.optInt("maxTokens", 1200),
                timeoutMs = json.optLong("timeoutMs", 60_000L),
            ).normalized()
        }
    }
}
