package app.absentmotion.aiagent.control

import app.absentmotion.aiagent.tools.EditorTool
import app.absentmotion.aiagent.tools.EditorToolRegistry
import app.absentmotion.aiagent.tools.ToolArg
import app.absentmotion.aiagent.tools.ToolResult
import app.absentmotion.editor.EditorState
import app.absentmotion.model.EffectDefinition
import app.absentmotion.model.EffectParam
import app.absentmotion.model.Keyframe
import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import org.json.JSONArray
import org.json.JSONObject

/**
 * ProjectControl: read and modify project-level settings.
 */
class InspectProjectSettingsTool(private val state: EditorState) : EditorTool() {
    override val name = "inspect_project_settings"
    override val description = "Returns project-level settings: title, resolution, FPS, background color, duration, layer count, media count."
    override fun run(input: JSONObject): ToolResult {
        val s = state.scene
        return ToolResult(true, JSONObject().apply {
            put("title", s.title)
            put("width", s.width)
            put("height", s.height)
            put("fps", s.fps)
            put("bgColor", s.bgColor)
            put("totalTimeMs", s.totalTime)
            put("durationFrames", s.lastFrame)
            put("depthOrder", s.depthOrder)
            put("pieceOrder", s.pieceOrder)
            put("layerCount", s.layers.size)
            put("mediaCount", s.media.size)
            put("bookmarkCount", s.bookmarks.size)
            put("selectedLayerId", state.selectedId)
            put("currentFrame", state.frame)
            put("currentTimeMs", state.timeMs)
        })
    }
}

class ModifyProjectSettingsTool(private val state: EditorState) : EditorTool() {
    override val name = "modify_project_settings"
    override val description = "Modifies project settings (resolution, FPS, background color, title)."
    override val args = listOf(
        ToolArg("title", "string", "Project title", required = false),
        ToolArg("width", "integer", "Project width in pixels", required = false),
        ToolArg("height", "integer", "Project height in pixels", required = false),
        ToolArg("fps", "integer", "Frame rate", required = false),
        ToolArg("bgColor", "string", "Background color as #RRGGBBAA or #RRGGBB", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val s = state.scene
        val width = input.optInt("width", s.width)
        val height = input.optInt("height", s.height)
        val fps = input.optInt("fps", s.fps)
        val bgColorStr = input.optString("bgColor", "").takeIf { it.isNotBlank() }
        var bgColor = s.bgColor
        if (bgColorStr != null) {
            bgColor = parseColor(bgColorStr)
        }
        state.edit(key = "ai-project-settings") { scene ->
            var result = scene.withSettings(width, height, fps, bgColor)
            if (input.has("title")) result = result.withTitle(input.getString("title"))
            result
        }
        return ToolResult(true, JSONObject().apply {
            put("title", input.optString("title", s.title))
            put("width", width)
            put("height", height)
            put("fps", fps)
            put("bgColor", bgColor)
        })
    }

    private fun parseColor(c: String): Int {
        return try {
            var hex = c.replace("#", "")
            if (hex.length == 6) hex = "ff" + hex
            java.lang.Long.parseLong(hex, 16).toInt()
        } catch (e: Exception) {
            0xFF000000.toInt()
        }
    }
}

/**
 * ClipControl: read and modify individual clips/layers.
 */
class SelectClipTool(private val state: EditorState) : EditorTool() {
    override val name = "select_clip"
    override val description = "Selects a layer/clip by its ID."
    override val args = listOf(ToolArg("layerId", "integer", "ID of the layer to select", required = true))
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.selectedId = id
        return ToolResult(true, layerToJson(layer, state.scene.fps))
    }
}

class TrimClipTool(private val state: EditorState) : EditorTool() {
    override val name = "trim_clip"
    override val description = "Trims a clip by setting its start and end time."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer to trim", required = true),
        ToolArg("startTimeMs", "integer", "New start time in ms", required = false),
        ToolArg("endTimeMs", "integer", "New end time in ms", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val start = if (input.has("startTimeMs")) input.optInt("startTimeMs") else layer.startTime
        val end = if (input.has("endTimeMs")) input.optInt("endTimeMs") else layer.endTime
        state.edit(key = "ai-trim-clip-$id") { scene ->
            scene.update(id) { it.withTimes(start, end) }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("startTimeMs", start)
            put("endTimeMs", end)
        })
    }
}

class MoveClipTool(private val state: EditorState) : EditorTool() {
    override val name = "move_clip"
    override val description = "Moves a clip to a new start time, preserving its duration."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer to move", required = true),
        ToolArg("startTimeMs", "integer", "New start time in ms", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val start = input.optInt("startTimeMs", -1)
        if (start < 0) return ToolResult(ok = false, error = "startTimeMs must be >= 0")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.edit(key = "ai-move-clip-$id") { scene ->
            scene.update(id) { it.movedTo(start) }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("startTimeMs", start)
            put("endTimeMs", start + layer.endTime - layer.startTime)
        })
    }
}

class DuplicateClipTool(private val state: EditorState) : EditorTool() {
    override val name = "duplicate_clip"
    override val description = "Duplicates a clip/layer."
    override val args = listOf(ToolArg("layerId", "integer", "ID of the layer to duplicate", required = true))
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val newId = System.currentTimeMillis()
        state.edit(key = "ai-duplicate-clip-$id") { scene ->
            val copy = layer.withId(newId)
            val newChildren = scene.node.children.mapIndexed { index, child ->
                if (child.name in Scene.LAYER_TAGS && Layer(child).id == id) listOf(child, copy.node) else listOf(child)
            }.flatten()
            Scene(scene.node.copy(children = newChildren))
        }
        return ToolResult(true, JSONObject().apply {
            put("originalLayerId", id)
            put("newLayerId", newId)
        })
    }
}

class DeleteClipTool(private val state: EditorState) : EditorTool() {
    override val name = "delete_clip"
    override val description = "Deletes a clip/layer by ID."
    override val args = listOf(ToolArg("layerId", "integer", "ID of the layer to delete", required = true))
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.edit(key = "ai-delete-clip-$id") { scene ->
            Scene(scene.node.copy(children = scene.node.children.filterNot { it.name in Scene.LAYER_TAGS && Layer(it).id == id }))
        }
        if (state.selectedId == id) state.selectedId = null
        return ToolResult(true, JSONObject().put("deletedLayerId", id))
    }
}

class SetLayerVisibilityTool(private val state: EditorState) : EditorTool() {
    override val name = "set_layer_visibility"
    override val description = "Shows or hides a layer."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("hidden", "boolean", "Whether the layer should be hidden", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val hidden = input.optBoolean("hidden", false)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.edit(key = "ai-layer-visibility-$id") { scene ->
            scene.update(id) { it.withHidden(hidden) }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("hidden", hidden)
        })
    }
}

class SetLayerLockTool(private val state: EditorState) : EditorTool() {
    override val name = "set_layer_lock"
    override val description = "Locks or unlocks a layer (all or timing only)."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("lock", "string", "Lock mode: 'all', 'timing', or 'none'", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val lock = input.optString("lock", "none")
        if (lock !in listOf("all", "timing", "none")) {
            return ToolResult(ok = false, error = "lock must be one of: all, timing, none")
        }
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val lockValue = if (lock == "none") null else lock
        state.edit(key = "ai-layer-lock-$id") { scene ->
            scene.update(id) { it.withLock(lockValue) }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("lock", lock)
        })
    }
}

class SetLayerTransformTool(private val state: EditorState) : EditorTool() {
    override val name = "set_layer_transform"
    override val description = "Sets layer transform properties: location (x,y,z), scale (x,y), rotation (degrees), skew (x,y), tilt (x,y)."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("location", "array", "[x, y, z] floats", required = false),
        ToolArg("scale", "array", "[x, y] floats", required = false),
        ToolArg("rotation", "number", "Rotation in degrees", required = false),
        ToolArg("opacity", "number", "Opacity 0-1", required = false),
        ToolArg("skew", "array", "[x, y] floats in degrees", required = false),
        ToolArg("tilt", "array", "[x, y] floats", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.edit(key = "ai-layer-transform-$id") { scene ->
            scene.update(id) { l ->
                var result: Layer = l
                if (input.has("location")) {
                    val arr = input.getJSONArray("location")
                    result = result.withTransform("location", arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat(), arr.getDouble(2).toFloat())
                }
                if (input.has("scale")) {
                    val arr = input.getJSONArray("scale")
                    result = result.withTransform("scale", arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat())
                }
                if (input.has("rotation")) {
                    result = result.withRotation(input.getDouble("rotation").toFloat())
                }
                if (input.has("opacity")) {
                    result = result.withTransform("opacity", input.getDouble("opacity").toFloat())
                }
                if (input.has("skew")) {
                    val arr = input.getJSONArray("skew")
                    result = result.withSkew(arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat())
                }
                if (input.has("tilt")) {
                    val arr = input.getJSONArray("tilt")
                    result = result.withTilt(arr.getDouble(0).toFloat(), arr.getDouble(1).toFloat())
                }
                result
            }
        }
        return ToolResult(true, layerToJson(state.scene.layer(id) ?: layer, state.scene.fps))
    }
}

class SetLayerOpacityTool(private val state: EditorState) : EditorTool() {
    override val name = "set_layer_opacity"
    override val description = "Sets a layer's opacity (0 to 1)."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("opacity", "number", "Opacity value 0-1", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val opacity = input.optDouble("opacity", -1.0)
        if (opacity < 0.0 || opacity > 1.0) return ToolResult(ok = false, error = "opacity must be between 0 and 1")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.edit(key = "ai-layer-opacity-$id") { scene ->
            scene.update(id) { it.withTransform("opacity", opacity.toFloat()) }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("opacity", opacity)
        })
    }
}

/**
 * AnimationControl: keyframe management.
 */
class AddKeyframeTool(private val state: EditorState) : EditorTool() {
    override val name = "add_keyframe"
    override val description = "Adds a keyframe to a layer property at the current frame (or specified time). Supports: location, scale, rotation, opacity, skew, tilt."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("property", "string", "Property name: location, scale, rotation, opacity, skew, tilt", required = true),
        ToolArg("value", "string", "Value string for the property", required = true),
        ToolArg("timeMs", "integer", "Time in ms (defaults to current frame time)", required = false),
        ToolArg("easing", "string", "Easing type (optional)", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val prop = input.optString("property", "")
        val value = input.optString("value", "")
        val timeMs = if (input.has("timeMs")) input.optInt("timeMs") else state.timeMs
        val easing = input.optString("easing", "").takeIf { it.isNotBlank() }
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val ref = when (prop) {
            "location" -> PropRef.Location
            "scale" -> PropRef.Scale
            "rotation" -> PropRef.Rotation
            "opacity" -> PropRef.Opacity
            "skew" -> PropRef.Skew
            "tilt" -> PropRef.Tilt
            else -> return ToolResult(ok = false, error = "Unknown property: $prop")
        }
        state.edit(key = "ai-add-keyframe-$id-$prop") { scene ->
            scene.update(id, timeMs) { l ->
                val updated = l.withValue(ref, value)
                if (easing != null) updated.withEasing(ref, app.absentmotion.model.Easing.parse(easing)) else updated
            }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("property", prop)
            put("value", value)
            put("timeMs", timeMs)
        })
    }
}

class InspectKeyframesTool(private val state: EditorState) : EditorTool() {
    override val name = "inspect_keyframes"
    override val description = "Returns keyframes for a layer property."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("property", "string", "Property name: location, scale, rotation, opacity, skew, tilt", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val prop = input.optString("property", "")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val ref = when (prop) {
            "location" -> PropRef.Location
            "scale" -> PropRef.Scale
            "rotation" -> PropRef.Rotation
            "opacity" -> PropRef.Opacity
            "skew" -> PropRef.Skew
            "tilt" -> PropRef.Tilt
            else -> return ToolResult(ok = false, error = "Unknown property: $prop")
        }
        val element = layer.element(ref) ?: return ToolResult(true, JSONObject().put("keyframes", JSONArray()))
        val keys = element.keyframes.map { k ->
            JSONObject().apply { put("t", k.t); put("v", k.v); if (k.e != null) put("e", k.e) }
        }
        return ToolResult(true, JSONObject().put("keyframes", JSONArray(keys)))
    }
}

/**
 * EffectsControl: discover and apply effects.
 */
class InspectEffectCatalogTool(private val state: EditorState) : EditorTool() {
    override val name = "inspect_effect_catalog"
    override val description = "Lists available effects with their parameters and valid ranges."
    override val args = listOf(
        ToolArg("category", "string", "Effect category filter (optional)", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val catalog = state.engine.effects.value
        val defs = if (input.has("category")) {
            catalog.listed(input.getString("category"))
        } else {
            catalog.definitions
        }
        return ToolResult(true, JSONObject().apply {
            put("effects", JSONArray().apply {
                defs.forEach { def ->
                    put(JSONObject().apply {
                        put("id", def.id)
                        put("key", def.key)
                        put("name", def.name)
                        put("category", def.category)
                        put("description", def.description)
                        put("native", def.native)
                        put("params", JSONArray().apply {
                            def.params.forEach { p -> put(effectParamToJson(p)) }
                        })
                    })
                }
            })
        })
    }
}

class ApplyEffectTool(private val state: EditorState) : EditorTool() {
    override val name = "apply_effect"
    override val description = "Applies an effect to a layer with optional parameter values."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("effectId", "string", "Effect ID from the catalog", required = true),
        ToolArg("params", "object", "Parameter key-value map (optional)", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val effectId = input.optString("effectId", "")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val catalog = state.engine.effects.value
        val def = catalog.find(effectId) ?: return ToolResult(ok = false, error = "Effect $effectId not found")
        state.edit(key = "ai-apply-effect-$id-$effectId") { scene ->
            scene.update(id) { l ->
                val params = if (input.has("params")) input.getJSONObject("params") else JSONObject()
                val propertyChildren = def.params.map { p ->
                    val default = if (params.has(p.id)) params.optString(p.id) else p.default
                    XmlNode("property", linkedMapOf("name" to p.id, "value" to default))
                }
                val effectNode = XmlNode("effect", linkedMapOf("id" to def.id, "key" to def.key), propertyChildren)
                l.copy(node = l.node.copy(children = l.node.children + effectNode))
            }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("effectId", effectId)
            put("effectName", def.name)
        })
    }
}

class ModifyEffectParamTool(private val state: EditorState) : EditorTool() {
    override val name = "modify_effect_param"
    override val description = "Modifies a parameter of an effect on a layer."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer", required = true),
        ToolArg("effectId", "string", "Effect ID", required = true),
        ToolArg("paramId", "string", "Parameter ID", required = true),
        ToolArg("value", "string", "New parameter value", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val effectId = input.optString("effectId", "")
        val paramId = input.optString("paramId", "")
        val value = input.optString("value", "")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        state.edit(key = "ai-modify-effect-param-$id-$effectId-$paramId") { scene ->
            scene.update(id) { l ->
                val effectIdx = l.node.children.indexOfFirst { it.name == "effect" && it["id"] == effectId }
                if (effectIdx < 0) return@update l
                val effect = l.node.children[effectIdx]
                val propIdx = effect.children.indexOfFirst { it.name == "property" && it["name"] == paramId }
                val newEffect = if (propIdx >= 0) {
                    effect.copy(children = effect.children.mapIndexed { i, child ->
                        if (i == propIdx) child.with("value", value) else child
                    })
                } else {
                    effect.copy(children = effect.children + XmlNode("property", linkedMapOf("name" to paramId, "value" to value)))
                }
                l.copy(node = l.node.copy(children = l.node.children.mapIndexed { i, child ->
                    if (i == effectIdx) newEffect else child
                }))
            }
        }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("effectId", effectId)
            put("paramId", paramId)
            put("value", value)
        })
    }
}

/**
 * Undo/redo control.
 */
class UndoTool(private val state: EditorState) : EditorTool() {
    override val name = "undo"
    override val description = "Undoes the last AI editing operation (uses editor history)."
    override fun run(input: JSONObject): ToolResult {
        state.undo()
        return ToolResult(true, JSONObject().put("undone", true))
    }
}

class RedoTool(private val state: EditorState) : EditorTool() {
    override val name = "redo"
    override val description = "Redoes the last undone AI editing operation."
    override fun run(input: JSONObject): ToolResult {
        state.redo()
        return ToolResult(true, JSONObject().put("redone", true))
    }
}

class AIRollbackTool(private val state: EditorState, private val tx: EditorTransaction) : EditorTool() {
    override val name = "ai_rollback"
    override val description = "Rolls back to the most recent AI snapshot (undoes all AI edits since the snapshot)."
    override val args = listOf(ToolArg("label", "string", "Snapshot label to roll back to (optional, defaults to most recent)", required = false))
    override fun run(input: JSONObject): ToolResult {
        val label = input.optString("label", "").takeIf { it.isNotBlank() }
        val ok = if (label != null) tx.rollbackTo(label) else tx.undoLast()
        return ToolResult(ok, JSONObject().put("rolledBack", ok))
    }
}

class AISnapshotTool(private val state: EditorState, private val tx: EditorTransaction) : EditorTool() {
    override val name = "ai_snapshot"
    override val description = "Creates an AI snapshot before a batch of operations, enabling rollback."
    override val args = listOf(ToolArg("label", "string", "Snapshot label", required = true))
    override fun run(input: JSONObject): ToolResult {
        val label = input.optString("label", "")
        if (label.isBlank()) return ToolResult(ok = false, error = "label is required")
        val snap = tx.snapshot(label)
        return ToolResult(true, snap.toJson())
    }
}

/**
 * Builds the complete read-write tool registry for Milestone 2.
 */
fun buildReadWriteToolRegistry(state: EditorState, tx: EditorTransaction): EditorToolRegistry {
    return EditorToolRegistry(
        listOf(
            // Project control
            InspectProjectSettingsTool(state),
            ModifyProjectSettingsTool(state),
            // Clip control
            SelectClipTool(state),
            TrimClipTool(state),
            MoveClipTool(state),
            DuplicateClipTool(state),
            DeleteClipTool(state),
            // Layer control
            SetLayerVisibilityTool(state),
            SetLayerLockTool(state),
            SetLayerTransformTool(state),
            SetLayerOpacityTool(state),
            // Animation control
            AddKeyframeTool(state),
            InspectKeyframesTool(state),
            // Effects control
            InspectEffectCatalogTool(state),
            ApplyEffectTool(state),
            ModifyEffectParamTool(state),
            // Undo/redo
            UndoTool(state),
            RedoTool(state),
            AISnapshotTool(state, tx),
            AIRollbackTool(state, tx)
        )
    )
}
