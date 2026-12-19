package app.absentmotion.aiagent.planner

import app.absentmotion.aiagent.core.AiCancellationToken
import app.absentmotion.aiagent.core.AiChatMessage
import app.absentmotion.aiagent.core.AiChatRequest
import app.absentmotion.aiagent.core.AiProvider
import app.absentmotion.aiagent.core.AiProviderConfig
import app.absentmotion.aiagent.tools.EditorToolRegistry
import org.json.JSONArray
import org.json.JSONObject

class AiPlanner(
    private val provider: AiProvider,
) {
    fun plan(
        instruction: String,
        config: AiProviderConfig,
        projectContext: JSONObject,
        tools: EditorToolRegistry,
        cancel: AiCancellationToken = AiCancellationToken(),
    ): AiPlanResult {
        val prompt = buildPrompt(instruction, projectContext, tools)
        val response = provider.complete(
            config = config,
            request = AiChatRequest(
                messages = listOf(
                    AiChatMessage("system", SYSTEM_PROMPT),
                    AiChatMessage("user", prompt),
                ),
                temperature = config.temperature,
                maxTokens = config.maxTokens,
            ),
            cancel = cancel,
        )
        val json = extractJsonObject(response.text)
            ?: return AiPlanResult.Error("Model did not return a valid JSON plan.", rawText = response.text)
        val plan = runCatching { AiEditPlan.fromJson(json) }.getOrElse {
            return AiPlanResult.Error("Model returned an invalid plan structure: ${it.message}", rawText = response.text)
        }
        val validation = validate(plan, tools)
        return if (validation.valid) AiPlanResult.Ready(plan, rawText = response.text)
        else AiPlanResult.Invalid(plan, validation.errors, rawText = response.text)
    }

    fun buildPrompt(instruction: String, projectContext: JSONObject, tools: EditorToolRegistry): String {
        val toolList = JSONArray().apply {
            tools.all().forEach { t ->
                put(JSONObject().apply {
                    put("name", t.name)
                    put("description", t.description)
                    put("args", JSONArray().apply { t.args.forEach { a -> put(JSONObject().apply {
                        put("name", a.name); put("type", a.type); put("required", a.required); put("description", a.description)
                    }) } })
                })
            }
        }
        return buildString {
            appendLine("User instruction:")
            appendLine(instruction.trim())
            appendLine()
            appendLine("Current project context (JSON):")
            appendLine(projectContext.toString())
            appendLine()
            appendLine("Available editor tools (use these exact tool names in operations). Some tools mutate the project when executed by the app after user approval):")
            appendLine(toolList.toString())
            appendLine()
            appendLine("Return only a JSON object with this shape:")
            appendLine("""{"objective":"...","summary":"...","projectContext":{...},"operations":[{"tool":"tool_name","args":{},"reason":"...","requiresConfirmation":false,"destructive":false}],"assumptions":["..."],"risks":["..."]}""")
            appendLine("Rules: operations must reference known tool names; no code; no destructive operations without requiresConfirmation=true; if the request cannot be completed with available tools, return an empty operations list and explain in assumptions/risks. For editing requests, prefer executable mutation tools when available.")
        }
    }

    fun validate(plan: AiEditPlan, tools: EditorToolRegistry): PlanValidationResult {
        val errors = mutableListOf<String>()
        if (plan.objective.isBlank()) errors += "objective is required"
        plan.operations.forEachIndexed { index, op ->
            if (op.tool.isBlank()) {
                errors += "operations[$index].tool is required"
                return@forEachIndexed
            }
            val tool = tools.get(op.tool)
            if (tool == null) {
                errors += "operations[$index] references unknown tool '${op.tool}'"
                return@forEachIndexed
            }
            tool.validate(op.args)?.let { errors += "operations[$index] (${op.tool}): $it" }
            if (op.destructive && !op.requiresConfirmation) {
                errors += "operations[$index] (${op.tool}) is destructive and must require confirmation"
            }
        }
        return PlanValidationResult(errors.isEmpty(), errors)
    }

    companion object {
        const val SYSTEM_PROMPT = "You are AbsentMotion AI, a planning assistant for a video editor. " +
            "You must produce a safe, structured editing plan. " +
            "Never output executable code. Never invent unavailable tools. " +
            "Only propose operations that can be expressed as tool calls from the provided tool list. " +
            "If information is missing, include assumptions and risks. " +
            "Return JSON only."

        fun extractJsonObject(text: String): JSONObject? {
            val trimmed = text.trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                return runCatching { JSONObject(trimmed) }.getOrNull()
            }
            val fence = Regex("```(?:json)?\\s*(\\{.*?\\})\\s*```", RegexOption.DOT_MATCHES_ALL).find(trimmed)
            if (fence != null) return runCatching { JSONObject(fence.groupValues[1]) }.getOrNull()
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start >= 0 && end > start) {
                return runCatching { JSONObject(trimmed.substring(start, end + 1)) }.getOrNull()
            }
            return null
        }
    }
}

sealed class AiPlanResult {
    data class Ready(val plan: AiEditPlan, val rawText: String = "") : AiPlanResult()
    data class Invalid(val plan: AiEditPlan, val errors: List<String>, val rawText: String = "") : AiPlanResult()
    data class Error(val message: String, val rawText: String = "") : AiPlanResult()
}
