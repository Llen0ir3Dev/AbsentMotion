package app.absentmotion.aiagent

import app.absentmotion.aiagent.core.AiModelInfo

/**
 * Detects and reports model capabilities based on provider metadata and
 * model identifiers. Capabilities are inferred from metadata where available
 * and handled gracefully when unknown.
 */
object AiCapabilityDetector {
    data class ModelCapabilities(
        val id: String,
        val provider: String,
        val supportsText: Boolean = true,
        val supportsToolCalling: Boolean = false,
        val supportsStreaming: Boolean = false,
        val supportsImageInput: Boolean = false,
        val supportsStructuredOutput: Boolean = false,
        val contextLength: Int? = null,
        val reliableForAutonomousEditing: Boolean = false,
    )

    fun detect(model: AiModelInfo): ModelCapabilities {
        val idLower = model.id.lowercase()
        val providerLower = model.provider.lowercase()

        // OpenRouter metadata
        val supportsToolCalling = model.supportsVision != null && model.supportsVision == true
            || idLower.contains("tool") || idLower.contains("function")
            || providerLower == "openrouter" && idLower.contains("gpt")
            || idLower.contains("claude")
            || idLower.contains("gemini")
            || idLower.contains("nemotron")

        val supportsStreaming = providerLower == "openrouter"
            || providerLower == "xai"
            || providerLower == "nvidia"
            || idLower.contains("gemini")
            || idLower.contains("claude")

        val supportsImageInput = model.supportsVision == true
            || idLower.contains("vision")
            || idLower.contains("vl")
            || idLower.contains("gemini")
            || idLower.contains("claude")

        val supportsStructuredOutput = supportsToolCalling || idLower.contains("json")

        // Autonomous editing reliability: needs tool calling + text generation
        val supportsText = true
        val reliable = supportsText && supportsToolCalling && (model.contextLength ?: 0) >= 32_000

        return ModelCapabilities(
            id = model.id,
            provider = model.provider,
            supportsText = true,
            supportsToolCalling = supportsToolCalling,
            supportsStreaming = supportsStreaming,
            supportsImageInput = supportsImageInput,
            supportsStructuredOutput = supportsStructuredOutput,
            contextLength = model.contextLength,
            reliableForAutonomousEditing = reliable,
        )
    }

    fun describe(caps: ModelCapabilities): String {
        val parts = mutableListOf<String>()
        if (caps.supportsToolCalling) parts.add("appels d'outils")
        if (caps.supportsStreaming) parts.add("streaming")
        if (caps.supportsImageInput) parts.add("image")
        if (caps.supportsStructuredOutput) parts.add("sortie structurée")
        caps.contextLength?.let { parts.add("contexte ${it / 1000}k tokens") }
        return if (parts.isEmpty()) "capacités inconnues" else parts.joinToString(" • ")
    }
}
