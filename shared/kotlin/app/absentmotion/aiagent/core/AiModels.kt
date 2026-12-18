package app.absentmotion.aiagent.core

import org.json.JSONArray
import org.json.JSONObject

data class AiChatMessage(
    val role: String,
    val content: String,
    val name: String? = null,
    val toolCallId: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("role", role)
        put("content", content)
        if (name != null) put("name", name)
        if (toolCallId != null) put("tool_call_id", toolCallId)
    }
}

data class AiToolSchema(
    val name: String,
    val description: String,
    val parameters: JSONObject,
) {
    fun toOpenAiToolJson(): JSONObject = JSONObject().apply {
        put("type", "function")
        put("function", JSONObject().apply {
            put("name", name)
            put("description", description)
            put("parameters", parameters)
        })
    }
}

data class AiToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String,
)

data class AiUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0,
)

data class AiChatRequest(
    val messages: List<AiChatMessage>,
    val tools: List<AiToolSchema> = emptyList(),
    val toolChoice: String? = if (tools.isNotEmpty()) "auto" else null,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
)

sealed class AiResult<out T> {
    data class Ok<T>(val value: T) : AiResult<T>()
    data class Err(val message: String, val cause: Throwable? = null, val code: Int? = null) : AiResult<Nothing>()
}

data class AiResponse(
    val text: String,
    val toolCalls: List<AiToolCall> = emptyList(),
    val usage: AiUsage = AiUsage(),
    val raw: JSONObject? = null,
)

class AiCancelledException(message: String = "AI request cancelled") : RuntimeException(message)
class AiProviderException(message: String, val statusCode: Int? = null, cause: Throwable? = null) : RuntimeException(message, cause)

fun JSONObject.optUsage(): AiUsage {
    val usage = optJSONObject("usage") ?: return AiUsage()
    return AiUsage(
        promptTokens = usage.optInt("prompt_tokens", 0),
        completionTokens = usage.optInt("completion_tokens", 0),
        totalTokens = usage.optInt("total_tokens", 0),
    )
}

fun JSONObject.optToolCalls(): List<AiToolCall> {
    val calls = optJSONArray("tool_calls") ?: return emptyList()
    val out = ArrayList<AiToolCall>(calls.length())
    for (i in 0 until calls.length()) {
        val c = calls.optJSONObject(i) ?: continue
        val fn = c.optJSONObject("function") ?: continue
        out += AiToolCall(
            id = c.optString("id", "call_$i"),
            name = fn.optString("name", ""),
            argumentsJson = fn.optString("arguments", "{}"),
        )
    }
    return out
}

fun JSONArray.toMessageList(): List<AiChatMessage> = buildList {
    for (i in 0 until length()) {
        val o = optJSONObject(i) ?: continue
        add(AiChatMessage(role = o.optString("role"), content = o.optString("content")))
    }
}
