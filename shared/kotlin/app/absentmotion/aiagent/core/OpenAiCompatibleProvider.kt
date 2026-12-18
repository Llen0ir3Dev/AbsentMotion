package app.absentmotion.aiagent.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class OpenAiCompatibleProvider : AiProvider {
    override val name: String = "openai-compatible"

    override fun complete(config: AiProviderConfig, request: AiChatRequest, cancel: AiCancellationToken): AiResponse {
        val normalized = config.normalized()
        require(normalized.endpoint.isNotBlank()) { "AI endpoint is empty" }
        require(normalized.model.isNotBlank()) { "AI model is empty" }
        require(normalized.apiKey.isNotBlank()) { "AI API key is missing" }
        cancel.throwIfCancelled()

        val body = buildRequestBody(normalized, request, stream = false)
        val conn = openConnection(normalized, body, cancel)
        try {
            val code = conn.responseCode
            val text = readBody(conn, code)
            if (code !in 200..299) throw AiProviderException(parseProviderError(text, code), code)
            return parseCompletion(JSONObject(text))
        } finally {
            conn.disconnect()
        }
    }

    override fun stream(
        config: AiProviderConfig,
        request: AiChatRequest,
        cancel: AiCancellationToken,
        onDelta: (String) -> Unit,
    ): AiResponse {
        val normalized = config.normalized()
        require(normalized.endpoint.isNotBlank()) { "AI endpoint is empty" }
        require(normalized.model.isNotBlank()) { "AI model is empty" }
        require(normalized.apiKey.isNotBlank()) { "AI API key is missing" }
        cancel.throwIfCancelled()

        val body = buildRequestBody(normalized, request, stream = true)
        val conn = openConnection(normalized, body, cancel)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = readBody(conn, code)
                throw AiProviderException(parseProviderError(err, code), code)
            }
            val contentType = conn.getHeaderField("Content-Type") ?: ""
            if (!contentType.contains("text/event-stream")) {
                return parseCompletion(JSONObject(readStream(conn.inputStream))).also {
                    if (it.text.isNotEmpty()) onDelta(it.text)
                }
            }
            return parseSse(conn, cancel, onDelta)
        } finally {
            conn.disconnect()
        }
    }

    fun buildRequestBody(config: AiProviderConfig, request: AiChatRequest, stream: Boolean): JSONObject {
        return JSONObject().apply {
            put("model", config.model)
            put("messages", JSONArray().apply { request.messages.forEach { put(it.toJson()) } })
            put("temperature", request.temperature ?: config.temperature)
            put("max_tokens", request.maxTokens ?: config.maxTokens)
            put("stream", stream)
            if (request.tools.isNotEmpty()) {
                put("tools", JSONArray().apply { request.tools.forEach { put(it.toOpenAiToolJson()) } })
                if (request.toolChoice != null) put("tool_choice", request.toolChoice)
            }
        }
    }

    private fun openConnection(config: AiProviderConfig, body: JSONObject, cancel: AiCancellationToken): HttpURLConnection {
        val conn = (URL(config.endpoint).openConnection() as HttpURLConnection)
        conn.requestMethod = "POST"
        conn.connectTimeout = config.timeoutMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        conn.readTimeout = config.timeoutMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer ${config.apiKey}")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("HTTP-Referer", "https://absentmotion.app")
        conn.setRequestProperty("X-Title", "AbsentMotion AI")
        cancel.onCancel { runCatching { conn.disconnect() } }
        cancel.throwIfCancelled()
        conn.outputStream.use { os ->
            os.write(body.toString().toByteArray(Charsets.UTF_8))
        }
        return conn
    }

    private fun readBody(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        return readStream(stream)
    }

    private fun readStream(stream: java.io.InputStream): String = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun parseCompletion(root: JSONObject): AiResponse {
        val choices = root.optJSONArray("choices") ?: JSONArray()
        val choice0 = choices.optJSONObject(0) ?: JSONObject()
        val message = choice0.optJSONObject("message") ?: JSONObject()
        val text = when (val content = message.opt("content")) {
            is String -> content
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i) ?: continue
                    val t = part.optString("text", part.optString("content", ""))
                    if (t.isNotEmpty()) append(t)
                }
            }
            null -> ""
            else -> message.optString("content", "")
        }
        return AiResponse(
            text = text,
            toolCalls = message.optToolCalls(),
            usage = root.optUsage(),
            raw = root,
        )
    }

    private fun parseSse(conn: HttpURLConnection, cancel: AiCancellationToken, onDelta: (String) -> Unit): AiResponse {
        val reader = conn.inputStream.bufferedReader(Charsets.UTF_8)
        val text = StringBuilder()
        val toolCalls = LinkedHashMap<Int, MutableMap<String, String>>()
        var usage = AiUsage()
        reader.useLines { lines ->
            for (line in lines) {
                cancel.throwIfCancelled()
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val chunk = runCatching { JSONObject(data) }.getOrNull() ?: continue
                usage = chunk.optUsage().takeIf { it.totalTokens > 0 } ?: usage
                val choice = chunk.optJSONArray("choices")?.optJSONObject(0) ?: continue
                val delta = choice.optJSONObject("delta") ?: continue
                val deltaText = delta.optString("content", "")
                if (deltaText.isNotEmpty()) {
                    text.append(deltaText)
                    onDelta(deltaText)
                }
                val calls = delta.optJSONArray("tool_calls") ?: continue
                for (i in 0 until calls.length()) {
                    val c = calls.optJSONObject(i) ?: continue
                    val idx = c.optInt("index", i)
                    val entry = toolCalls.getOrPut(idx) { mutableMapOf("id" to "call_$idx", "name" to "", "arguments" to "") }
                    if (c.has("id")) entry["id"] = c.optString("id")
                    val fn = c.optJSONObject("function") ?: continue
                    if (fn.has("name")) entry["name"] = (entry["name"] ?: "") + fn.optString("name")
                    if (fn.has("arguments")) entry["arguments"] = (entry["arguments"] ?: "") + fn.optString("arguments")
                }
            }
        }
        val calls = toolCalls.keys.sorted().map { i ->
            val e = toolCalls.getValue(i)
            AiToolCall(e["id"].orEmpty(), e["name"].orEmpty(), e["arguments"].orEmpty().ifBlank { "{}" })
        }
        return AiResponse(text = text.toString(), toolCalls = calls, usage = usage)
    }

    fun parseProviderError(body: String, code: Int): String {
        val msg = runCatching {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")
                ?: root.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        return msg?.take(500) ?: "AI provider error (HTTP $code)"
    }
}
