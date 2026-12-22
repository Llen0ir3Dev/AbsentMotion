package app.absentmotion.aiagent

import app.absentmotion.aiagent.context.ProjectContextBuilder
import app.absentmotion.editor.EditorState
import org.json.JSONArray
import org.json.JSONObject

/**
 * Compact, selective project context for the agent.
 *
 * Only includes what the agent needs to reason about the current editing
 * environment. Designed to respect model context limits by excluding full
 * project JSON and raw media data.
 */
data class AiProjectContext(
    val projectId: String,
    val projectTitle: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val durationMs: Int,
    val layerCount: Int,
    val mediaCount: Int,
    val currentTimeMs: Int,
    val currentFrame: Int,
    val selectedLayerId: Long?,
    val layers: List<AiLayerInfo>,
    val media: List<AiMediaInfo>,
    val effects: List<AiEffectInfo>,
    val transitions: List<String>,
    val hasCamera: Boolean,
    val hasLight: Boolean,
    val backgroundColor: String,
    val generatedAtMs: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("projectId", projectId)
        put("projectTitle", projectTitle)
        put("width", width)
        put("height", height)
        put("fps", fps)
        put("durationMs", durationMs)
        put("layerCount", layerCount)
        put("mediaCount", mediaCount)
        put("currentTimeMs", currentTimeMs)
        put("currentFrame", currentFrame)
        put("selectedLayerId", selectedLayerId ?: JSONObject.NULL)
        put("layers", JSONArray().apply { layers.forEach { put(it.toJson()) } })
        put("media", JSONArray().apply { media.forEach { put(it.toJson()) } })
        put("effects", JSONArray().apply { effects.forEach { put(it.toJson()) } })
        put("transitions", JSONArray(transitions))
        put("hasCamera", hasCamera)
        put("hasLight", hasLight)
        put("backgroundColor", backgroundColor)
        put("generatedAtMs", generatedAtMs)
    }

    fun toCompactString(): String {
        val sb = StringBuilder()
        sb.append("Projet: $projectTitle ($width x $height, $fps fps, ${durationMs}ms)\n")
        sb.append("Calque sélectionné: ${selectedLayerId ?: "aucun"}\n")
        sb.append("Calques (${layers.size}):\n")
        layers.forEach { l ->
            sb.append("  - id=${l.id} kind=${l.kind} label='${l.label}' ${l.startMs}..${l.endMs}ms hidden=${l.hidden} locked=${l.locked}\n")
        }
        sb.append("Médias (${media.size}):\n")
        media.forEach { m ->
            sb.append("  - id=${m.id} uri=${m.uri}\n")
        }
        sb.append("Effets disponibles (${effects.size}): ${effects.map { it.id }.joinToString(", ")}\n")
        sb.append("Transitions: ${transitions.joinToString(", ")}\n")
        sb.append("Caméra: ${if (hasCamera) "présente" else "absente"}, Lumière: ${if (hasLight) "présente" else "absente"}\n")
        return sb.toString()
    }
}

data class AiLayerInfo(
    val id: Long,
    val kind: String,
    val label: String,
    val startMs: Int,
    val endMs: Int,
    val hidden: Boolean,
    val locked: Boolean,
    val opacity: Float = 1f,
    val location: String = "",
    val scale: String = "",
    val rotation: Float = 0f,
    val effectCount: Int = 0,
    val keyframeCount: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind)
        put("label", label)
        put("startMs", startMs)
        put("endMs", endMs)
        put("hidden", hidden)
        put("locked", locked)
        put("opacity", opacity)
        put("location", location)
        put("scale", scale)
        put("rotation", rotation)
        put("effectCount", effectCount)
        put("keyframeCount", keyframeCount)
    }
}

data class AiMediaInfo(
    val id: String,
    val uri: String,
    val title: String,
    val kind: String,
    val durationMs: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("uri", uri)
        put("title", title)
        put("kind", kind)
        put("durationMs", durationMs)
    }
}

data class AiEffectInfo(
    val id: String,
    val key: String,
    val name: String,
    val category: String,
    val paramCount: Int,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("key", key)
        put("name", name)
        put("category", category)
        put("paramCount", paramCount)
    }
}

/**
 * Builds a compact project context from the current editor state.
 *
 * Uses the existing ProjectContextBuilder where available and supplements it
 * with per-layer details the agent needs for planning.
 */
object AiProjectContextBuilder {
    private val base = ProjectContextBuilder()

    fun build(state: EditorState, projectId: String): AiProjectContext {
        val scene = state.scene
        val layers = scene.layers.map { layer ->
            val effectNodes = layer.node.children.filter { it.name == "effect" }
            val keyframeCount = layer.node.descendantsNamed("kf").size
            AiLayerInfo(
                id = layer.id,
                kind = layer.kind,
                label = layer.label,
                startMs = layer.startTime,
                endMs = layer.endTime,
                hidden = layer.hidden,
                locked = layer.locked,
                opacity = layer.opacity,
                location = layer.location.joinToString(","),
                scale = layer.scale.joinToString(","),
                rotation = layer.rotation,
                effectCount = effectNodes.size,
                keyframeCount = keyframeCount,
            )
        }
        val media = scene.media.mapIndexed { index, m ->
            AiMediaInfo(
                id = index.toString(),
                uri = m.uri,
                title = m.title,
                kind = if (m.type.contains("video", ignoreCase = true)) "video" else "image",
                durationMs = m.duration.toInt().coerceAtLeast(0),
            )
        }
        val effectsArr = base.listAvailableEffects(state)
        val effects = buildList {
            for (i in 0 until effectsArr.length()) {
                val o = effectsArr.optJSONObject(i) ?: continue
                val id = o.optString("id", "")
                if (id.isBlank()) continue
                add(
                    AiEffectInfo(
                        id = id,
                        key = o.optString("key", ""),
                        name = o.optString("name", id),
                        category = o.optString("category", ""),
                        paramCount = o.optInt("paramCount", 0),
                    )
                )
            }
        }
        val transitionsArr = base.listAvailableTransitions()
        val transitions = buildList {
            for (i in 0 until transitionsArr.length()) {
                val o = transitionsArr.optJSONObject(i) ?: continue
                val g = o.optString("group", "")
                if (g.isNotBlank()) add(g)
            }
        }.takeIf { it.isNotEmpty() } ?: listOf("Fade", "Crossfade", "Slide Left", "Slide Right")
        return AiProjectContext(
            projectId = projectId,
            projectTitle = scene.title,
            width = scene.width,
            height = scene.height,
            fps = scene.fps,
            durationMs = scene.totalTime,
            layerCount = layers.size,
            mediaCount = media.size,
            currentTimeMs = state.timeMs,
            currentFrame = state.frame,
            selectedLayerId = state.selectedId,
            layers = layers,
            media = media,
            effects = effects,
            transitions = transitions,
            hasCamera = layers.any { it.kind == "camera" },
            hasLight = layers.any { it.kind == "light" },
            backgroundColor = scene.bgColor.toString(),
        )
    }
}

private fun app.absentmotion.model.XmlNode.descendantsNamed(name: String): Int {
    var count = 0
    fun walk(node: app.absentmotion.model.XmlNode) {
        node.children.forEach { child ->
            if (child.name == name) count++
            walk(child)
        }
    }
    walk(this)
    return count
}
