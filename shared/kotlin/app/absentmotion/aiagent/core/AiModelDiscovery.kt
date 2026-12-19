package app.absentmotion.aiagent.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AiModelInfo(
    val id: String,
    val name: String = id,
    val provider: String = "",
    val contextLength: Int? = null,
    val supportsVision: Boolean? = null,
)

class AiModelDiscovery {
    fun listModels(config: AiProviderConfig, timeoutMs: Int = 20_000): List<AiModelInfo> {
        val normalized = config.normalized()
        val endpoint = modelsEndpoint(normalized) ?: return emptyList()
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            if (normalized.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${normalized.apiKey}")
            // OpenRouter recommends these headers; harmless elsewhere.
            setRequestProperty("HTTP-Referer", "https://absentmotion.app")
            setRequestProperty("X-Title", "AbsentMotion AI")
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("Model list failed ($code): ${body.take(300)}")
            return parseModels(JSONObject(body), normalized.provider)
        } finally {
            conn.disconnect()
        }
    }

    fun modelsEndpoint(config: AiProviderConfig): String? {
        val base = config.endpoint.trim().removeSuffix("/")
        return when {
            base.endsWith("/chat/completions") -> base.removeSuffix("/chat/completions") + "/models"
            base.endsWith("/v1") -> "$base/models"
            base.endsWith("/v1/models") -> base
            base.contains("/api/v1") -> base.substringBefore("/chat/completions").removeSuffix("/") + "/models"
            config.provider == AiProviderType.OPENROUTER -> "https://openrouter.ai/api/v1/models"
            config.provider == AiProviderType.XAI -> "https://api.x.ai/v1/models"
            config.provider == AiProviderType.NVIDIA -> "https://integrate.api.nvidia.com/v1/models"
            else -> null
        }
    }

    internal fun parseModels(root: JSONObject, provider: AiProviderType): List<AiModelInfo> {
        val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
        val out = ArrayList<AiModelInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim()
            if (id.isBlank()) continue
            val name = o.optString("name", id).ifBlank { id }
            val ctx = when {
                o.has("context_length") -> o.optInt("context_length")
                o.has("context_window") -> o.optInt("context_window")
                else -> null
            }?.takeIf { it > 0 }
            val vision = when {
                o.has("supports_vision") -> o.optBoolean("supports_vision")
                o.optJSONObject("architecture")?.optJSONArray("input_modalities")?.let { mods ->
                    (0 until mods.length()).any { mods.optString(it) == "image" }
                } == true -> true
                else -> null
            }
            out += AiModelInfo(id = id, name = name, provider = provider.label, contextLength = ctx, supportsVision = vision)
        }
        return out.sortedBy { it.id.lowercase() }
    }
}
