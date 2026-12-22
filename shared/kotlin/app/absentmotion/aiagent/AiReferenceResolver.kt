package app.absentmotion.aiagent

import app.absentmotion.editor.EditorState
import org.json.JSONObject

/**
 * Resolves natural language references (e.g. "this clip", "the previous layer",
 * "the title you created earlier") to actual layer IDs using editor state and
 * task history.
 *
 * Layer names are not relied upon exclusively because multiple layers may share
 * identical names. Stable IDs and task history are used instead.
 */
object AiReferenceResolver {
    /**
     * Resolve a reference string to a layer ID.
     * Returns null if the reference cannot be confidently resolved.
     */
    fun resolve(
        reference: String?,
        state: EditorState,
        task: AiTask?,
    ): Long? {
        if (reference.isNullOrBlank()) return null
        val ref = reference.trim().lowercase()

        val scene = state.scene
        val selectedId = state.selectedId

        // Direct ID reference
        val idRef = ref.toLongOrNull()
        if (idRef != null && scene.layer(idRef) != null) return idRef

        // "this clip" / "this layer" / "the selected layer" -> current selection
        if (ref in listOf("this clip", "this layer", "the selected layer", "selected", "current")) {
            return selectedId
        }

        // "the previous clip / layer" -> layer before selected in timeline order
        if (ref in listOf("the previous clip", "the previous layer", "previous clip", "previous layer", "last clip")) {
            selectedId?.let { sel ->
                val idx = scene.layers.indexOfFirst { it.id == sel }
                if (idx > 0) return scene.layers[idx - 1].id
            }
            return null
        }

        // "the next clip / layer" -> layer after selected
        if (ref in listOf("the next clip", "the next layer", "next clip", "next layer")) {
            selectedId?.let { sel ->
                val idx = scene.layers.indexOfFirst { it.id == sel }
                if (idx >= 0 && idx < scene.layers.size - 1) return scene.layers[idx + 1].id
            }
            return null
        }

        // "all clips on this track" / "all layers" -> not a single ID, handled separately
        // For now return null for multi-reference

        // Named reference: try to find a layer with matching label
        val matching = scene.layers.filter { it.label.lowercase().contains(ref) }
        if (matching.size == 1) return matching.first().id
        if (matching.isNotEmpty()) {
            // Prefer selected or most recent
            val selectedMatch = matching.firstOrNull { it.id == selectedId }
            if (selectedMatch != null) return selectedMatch.id
            return matching.last().id
        }

        // Task-history reference: "the title you created earlier"
        task?.steps?.lastOrNull { s ->
            s.state == AiStepState.COMPLETED && (s.reason.contains(ref, ignoreCase = true) || s.tool.contains(ref, ignoreCase = true))
        }?.let { step ->
            val layerId = step.args.optLong("layerId", -1L)
            if (layerId > 0 && scene.layer(layerId) != null) return layerId
        }

        return null
    }

    /**
     * Resolve multiple layers for references like "all clips on this track".
     */
    fun resolveAll(reference: String?, state: EditorState): List<Long> {
        val ref = reference?.trim()?.lowercase() ?: return emptyList()
        val scene = state.scene
        return when {
            ref in listOf("all clips", "all layers", "every layer", "all layers on this track") ->
                scene.layers.map { it.id }
            else -> emptyList()
        }
    }
}

/**
 * Build a compact, human-readable layer descriptor for use in prompts and results.
 */
fun describeLayer(state: EditorState, layerId: Long): String {
    val layer = state.scene.layer(layerId) ?: return "calque inconnu ($layerId)"
    return "${layer.label} (${layer.kind}, id=${layer.id}, ${layer.startTime}..${layer.endTime}ms)"
}
