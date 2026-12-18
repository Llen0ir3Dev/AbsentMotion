package app.absentmotion.aiagent

import app.absentmotion.aiagent.context.ProjectContextBuilder
import app.absentmotion.aiagent.core.AiCancellationToken
import app.absentmotion.aiagent.core.AiChatMessage
import app.absentmotion.aiagent.core.AiChatRequest
import app.absentmotion.aiagent.core.AiConfigStore
import app.absentmotion.aiagent.core.AiProviderConfig
import app.absentmotion.aiagent.core.OpenAiCompatibleProvider
import app.absentmotion.aiagent.planner.AiPlanResult
import app.absentmotion.aiagent.planner.AiPlanner
import app.absentmotion.aiagent.tools.EditorToolRegistry
import app.absentmotion.aiagent.tools.buildReadOnlyToolRegistry
import app.absentmotion.editor.EditorState
import org.json.JSONObject

class AiAgentService(
    private val configStore: AiConfigStore,
    private val provider: OpenAiCompatibleProvider = OpenAiCompatibleProvider(),
    private val contextBuilder: ProjectContextBuilder = ProjectContextBuilder(),
) {
    fun loadConfig(): AiProviderConfig = configStore.load()
    fun saveConfig(config: AiProviderConfig) = configStore.save(config)

    fun toolRegistry(state: EditorState): EditorToolRegistry = buildReadOnlyToolRegistry(state, contextBuilder)

    fun projectContext(state: EditorState): JSONObject = contextBuilder.inspectProject(state)

    fun ask(
        state: EditorState,
        instruction: String,
        config: AiProviderConfig = loadConfig(),
        cancel: AiCancellationToken = AiCancellationToken(),
    ): String {
        val normalized = config.normalized()
        val ctx = contextBuilder.getTimeline(state.scene)
        val selected = contextBuilder.inspectSelectedClip(state)
        val system = "You are AbsentMotion AI, a copilot inside a video editor. " +
            "Use the provided project context. Do not claim to have modified the project. " +
            "If the user asks for edits, explain the concrete steps and mention that execution is not enabled in this foundation build."
        val user = buildString {
            appendLine("Instruction:")
            appendLine(instruction.trim())
            appendLine()
            appendLine("Project context JSON:")
            appendLine(ctx.toString())
            appendLine()
            appendLine("Selected clip JSON:")
            appendLine(selected.toString())
        }
        val response = provider.complete(
            normalized,
            AiChatRequest(
                messages = listOf(AiChatMessage("system", system), AiChatMessage("user", user)),
                temperature = normalized.temperature,
                maxTokens = normalized.maxTokens,
            ),
            cancel,
        )
        return response.text.ifBlank { "(No response text)" }
    }

    fun plan(
        state: EditorState,
        instruction: String,
        config: AiProviderConfig = loadConfig(),
        cancel: AiCancellationToken = AiCancellationToken(),
    ): AiPlanResult {
        val normalized = config.normalized()
        val planner = AiPlanner(provider)
        val tools = toolRegistry(state)
        val context = contextBuilder.getTimeline(state.scene).apply {
            put("selectedClip", contextBuilder.inspectSelectedClip(state))
        }
        return planner.plan(instruction, normalized, context, tools, cancel)
    }
}
