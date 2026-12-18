package app.absentmotion.aiagent.tools

import app.absentmotion.aiagent.core.AiToolSchema
import org.json.JSONArray
import org.json.JSONObject

data class ToolArg(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = false,
    val enumValues: List<String> = emptyList(),
)

data class ToolResult(
    val ok: Boolean,
    val data: Any? = null,
    val error: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("ok", ok)
        if (data != null) put("data", data)
        if (error != null) put("error", error)
    }
}

abstract class EditorTool {
    abstract val name: String
    abstract val description: String
    open val args: List<ToolArg> = emptyList()

    fun schema(): AiToolSchema {
        val props = JSONObject()
        val required = JSONArray()
        for (arg in args) {
            val p = JSONObject().apply {
                put("type", arg.type)
                put("description", arg.description)
                if (arg.enumValues.isNotEmpty()) put("enum", JSONArray(arg.enumValues))
            }
            props.put(arg.name, p)
            if (arg.required) required.put(arg.name)
        }
        val params = JSONObject().apply {
            put("type", "object")
            put("properties", props)
            put("required", required)
            put("additionalProperties", false)
        }
        return AiToolSchema(name, description, params)
    }

    fun validate(input: JSONObject): String? {
        for (arg in args) {
            val has = input.has(arg.name) && !input.isNull(arg.name)
            if (!has) {
                if (arg.required) return "Missing required argument: ${arg.name}"
                continue
            }
            val v = input.opt(arg.name)
            val typeOk = when (arg.type) {
                "string" -> v is String
                "integer" -> v is Int || v is Long
                "number" -> v is Number
                "boolean" -> v is Boolean
                "object" -> v is JSONObject
                "array" -> v is JSONArray
                else -> true
            }
            if (!typeOk) return "Argument '${arg.name}' must be of type ${arg.type}"
            if (arg.enumValues.isNotEmpty() && v is String && v !in arg.enumValues) {
                return "Argument '${arg.name}' must be one of: ${arg.enumValues.joinToString(", ")}"
            }
        }
        val allowed = args.map { it.name }.toSet()
        val keys = input.keys().asSequence().toList()
        val unknown = keys.filter { it !in allowed }
        if (unknown.isNotEmpty()) return "Unknown argument(s): ${unknown.joinToString(", ")}"
        return null
    }

    fun execute(input: JSONObject): ToolResult {
        validate(input)?.let { return ToolResult(ok = false, error = it) }
        return runCatching { run(input) }.getOrElse { e ->
            ToolResult(ok = false, error = e.message ?: e::class.java.simpleName)
        }
    }

    protected abstract fun run(input: JSONObject): ToolResult
}

class EditorToolRegistry(private val tools: List<EditorTool>) {
    private val byName = tools.associateBy { it.name }

    fun names(): List<String> = tools.map { it.name }
    fun schemas(): List<AiToolSchema> = tools.map { it.schema() }
    fun get(name: String): EditorTool? = byName[name]
    fun all(): List<EditorTool> = tools

    fun execute(name: String, input: JSONObject): ToolResult {
        val tool = byName[name] ?: return ToolResult(ok = false, error = "Unknown tool: $name")
        return tool.execute(input)
    }
}
