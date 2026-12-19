package app.absentmotion.aiagent.control

import app.absentmotion.aiagent.tools.EditorTool
import app.absentmotion.aiagent.tools.ToolArg
import app.absentmotion.aiagent.tools.ToolResult
import app.absentmotion.editor.EditorState
import app.absentmotion.model.EffectParam
import app.absentmotion.model.Layer
import app.absentmotion.model.Scene
import org.json.JSONArray
import org.json.JSONObject

/**
 * Snapshot of the editor scene for undo/redo support.
 * Scene is immutable (value class wrapping XmlNode), so a snapshot is just the serialized XML.
 */
data class EditorSnapshot(
    val sceneXml: String,
    val selectedId: Long?,
    val frame: Int,
    val label: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("sceneXml", sceneXml)
        put("selectedId", selectedId)
        put("frame", frame)
        put("label", label)
    }

    companion object {
        fun fromJson(json: JSONObject): EditorSnapshot {
            return EditorSnapshot(
                sceneXml = json.optString("sceneXml", ""),
                selectedId = json.optLong("selectedId", -1L).takeIf { it >= 0 },
                frame = json.optInt("frame", 0),
                label = json.optString("label", "snapshot")
            )
        }
    }
}

/**
 * Transactional editor control.
 * Wraps [EditorState.edit] so every mutation is recorded in the editor's undo history.
 * Additionally keeps a stack of [EditorSnapshot] for AI-level rollback.
 */
class EditorTransaction(private val state: EditorState) {

    private val snapshots = mutableListOf<EditorSnapshot>()

    /**
     * Push a snapshot before a potentially destructive operation.
     */
    fun snapshot(label: String): EditorSnapshot {
        val snap = EditorSnapshot(
            sceneXml = state.project.node.toXml(),
            selectedId = state.selectedId,
            frame = state.frame,
            label = label
        )
        snapshots.add(snap)
        return snap
    }

    /**
     * Roll back to the most recent snapshot, discarding everything after it.
     * Returns true if a rollback was performed.
     */
    fun rollbackTo(label: String): Boolean {
        val idx = snapshots.indexOfLast { it.label == label }
        if (idx < 0) return false
        val target = snapshots[idx]
        // Rebuild scene from XML if possible; otherwise just restore selection/frame.
        if (target.sceneXml.isNotBlank()) {
            try {
                val restored = Scene.parse(target.sceneXml)
                state.edit(key = "ai-rollback-$label") { restored }
            } catch (e: Exception) {
                return false
            }
        }
        state.selectedId = target.selectedId
        state.frame = target.frame
        // Drop snapshots after the rolled-back one
        while (snapshots.size > idx + 1) snapshots.removeAt(snapshots.size - 1)
        return true
    }

    /**
     * Roll back one step (the most recent snapshot).
     */
    fun undoLast(): Boolean {
        if (snapshots.isEmpty()) return false
        snapshots.removeAt(snapshots.size - 1)
        return if (snapshots.isEmpty()) false else rollbackTo(snapshots.last().label)
    }

    /**
     * Number of snapshots available for rollback.
     */
    fun snapshotCount(): Int = snapshots.size

    /**
     * Apply a scene-level change through [EditorState.edit], recording it in undo history.
     * Returns the resulting [Scene].
     */
    fun editScene(key: String, change: (Scene) -> Scene): Scene {
        val before = state.scene
        state.edit(key = key) { change(it) }
        return state.scene
    }

    /**
     * Apply a layer-level change to the currently selected layer via [EditorState.editSelected].
     */
    fun editSelectedLayer(key: String, change: (Layer) -> Layer): ToolResult {
        val id = state.selectedId ?: return ToolResult(ok = false, error = "No layer selected")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.editSelected(key = key) { change(layer) }
        return ToolResult(ok = true, data = JSONObject().put("layerId", id))
    }

    companion object {
        /**
         * Serialize an [EffectParam] value to its editor string representation.
         */
        fun formatParamValue(param: EffectParam, value: Any): String = when (param.kind) {
            "switch" -> (if (value == true || (value as? Number)?.toInt() == 1) "1" else "0")
            "color" -> {
                val s = value.toString()
                if (s.length == 7) "#ff" + s.drop(1) else s
            }
            else -> value.toString()
        }
    }
}

/**
 * Helper to build a JSON object representing a layer summary for tool results.
 */
fun layerToJson(layer: Layer, fps: Int): JSONObject {
    return JSONObject().apply {
        put("id", layer.id)
        put("kind", layer.kind)
        put("label", layer.label)
        put("startTimeMs", layer.startTime)
        put("endTimeMs", layer.endTime)
        put("durationMs", (layer.endTime - layer.startTime).coerceAtLeast(0))
        put("hidden", layer.hidden)
        put("locked", layer.locked)
        put("fillType", layer.fillType)
        put("opacity", layer.opacity)
        put("location", JSONArray(listOf(layer.location[0], layer.location[1], layer.location[2])))
        put("scale", JSONArray(listOf(layer.scale[0], layer.scale[1])))
        put("rotation", layer.rotation)
        put("mediaFill", if (layer.mediaFill != null) JSONObject().apply {
            put("uri", layer.mediaFill!!.uri)
            put("isImage", layer.mediaFill!!.isImage)
            put("speed", layer.mediaFill!!.speed)
        } else JSONObject())
    }
}

/**
 * Helper to build a JSON object representing an effect param schema for discovery.
 */
fun effectParamToJson(param: EffectParam): JSONObject {
    return JSONObject().apply {
        put("id", param.id)
        put("label", param.label)
        put("kind", param.kind)
        put("type", param.type)
        put("default", param.default)
        put("min", param.min)
        put("max", param.max)
        put("step", param.step)
        if (param.percent) put("percent", true)
        if (param.pixels) put("pixels", true)
        if (param.unit.isNotBlank()) put("unit", param.unit)
        if (param.options.isNotEmpty()) put("options", JSONArray(param.options))
    }
}
