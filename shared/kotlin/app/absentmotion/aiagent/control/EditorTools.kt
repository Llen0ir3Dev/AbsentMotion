package app.absentmotion.aiagent.control

import app.absentmotion.aiagent.tools.EditorTool
import app.absentmotion.aiagent.tools.EditorToolRegistry
import app.absentmotion.aiagent.tools.ToolArg
import app.absentmotion.aiagent.tools.ToolResult
import app.absentmotion.editor.EditorState
import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import app.absentmotion.model.keyframes
import app.absentmotion.model.canSplitAt
import app.absentmotion.model.pinnedPath
import app.absentmotion.model.withPinnedClock
import app.absentmotion.model.withSplit
import app.absentmotion.model.trimmedTo
import app.absentmotion.audio.soundUri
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

class SplitClipTool(private val state: EditorState) : EditorTool() {
    override val name = "split_clip"
    override val description = "Splits a clip/layer at a timeline position in milliseconds."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer to split", required = true),
        ToolArg("timeMs", "integer", "Timeline position in milliseconds where to split", required = true)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val timeMs = input.optInt("timeMs", -1)
        if (timeMs < 0) return ToolResult(ok = false, error = "timeMs must be >= 0")
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val frame = state.scene.frameAt(timeMs)
        if (!state.scene.canSplitAt(layer, frame)) return ToolResult(ok = false, error = "Cannot split layer $id at ${timeMs}ms")
        val newId = app.absentmotion.model.Layer.newId()
        val before = state.scene
        val next = before.withSplit(before.pinnedPath(layer).withPinnedClock(), frame, newId) ?: return ToolResult(ok = false, error = "Split failed")
        val finalScene = next
        state.edit(key = "ai-split-clip-$id") { _ -> finalScene }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id); put("timeMs", timeMs); put("frame", frame); put("newLayerId", newId)
        })
    }
}


private fun resolveAudioUri(state: EditorState, layer: app.absentmotion.model.Layer): String? {
    val sound = layer.soundUri
    if (!sound.isNullOrBlank()) return sound
    val src = layer.node["src"]
    if (!src.isNullOrBlank()) return src
    return state.scene.media.firstOrNull()?.uri
}

private fun decodePeaksCached(uri: String): app.absentmotion.audio.AudioPeaks? {
    return app.absentmotion.audio.Waveforms.peaks(uri)
}

private fun detectSilentRangesMs(
    peaks: app.absentmotion.audio.AudioPeaks,
    layer: app.absentmotion.model.Layer,
    threshold: Float,
    minSilenceMs: Int,
    paddingMs: Int,
): List<Pair<Int, Int>> {
    if (peaks.data.isEmpty()) return emptyList()
    val start = layer.startTime
    val end = layer.endTime
    val bin = app.absentmotion.audio.AudioPeaks.BIN_MS
    val ranges = ArrayList<Pair<Int, Int>>()
    var i = start
    while (i < end) {
        val p = peaks.peak((i - start).toDouble(), (i - start + bin).toDouble())
        if (p <= threshold) {
            val s = i
            var j = i
            while (j < end) {
                val p2 = peaks.peak((j - start).toDouble(), (j - start + bin).toDouble())
                if (p2 <= threshold) j += bin else break
            }
            val a = (s + paddingMs).coerceAtLeast(start)
            val b = (j - paddingMs).coerceAtMost(end)
            if (b - a >= minSilenceMs) ranges += a to b
            i = j
        } else i += bin
    }
    if (ranges.isEmpty()) return ranges
    val merged = ArrayList<Pair<Int, Int>>()
    var cur = ranges[0]
    for (k in 1 until ranges.size) {
        val n = ranges[k]
        if (n.first <= cur.second + 50) cur = cur.first to kotlin.math.max(cur.second, n.second) else { merged += cur; cur = n }
    }
    merged += cur
    return merged
}

class DetectSilenceTool(private val state: EditorState) : EditorTool() {
    override val name = "detect_silence"
    override val description = "Detects silent ranges in a clip's audio using waveform peaks. Returns timeline ranges in milliseconds."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer to analyze", required = true),
        ToolArg("threshold", "number", "Silence threshold 0..1 (default 0.03)", required = false),
        ToolArg("minSilenceMs", "integer", "Minimum silence duration in ms (default 400)", required = false),
        ToolArg("paddingMs", "integer", "Padding to keep around speech in ms (default 80)", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val uri = resolveAudioUri(state, layer) ?: return ToolResult(ok = false, error = "No audio/media source found for layer $id")
        val threshold = input.optDouble("threshold", 0.03).toFloat().coerceIn(0f, 1f)
        val minSilenceMs = input.optInt("minSilenceMs", 400).coerceAtLeast(50)
        val paddingMs = input.optInt("paddingMs", 80).coerceAtLeast(0)
        val peaks = decodePeaksCached(uri) ?: return ToolResult(ok = false, error = "Waveform not ready for this media yet. Open/play the clip once, then retry.")
        val ranges = detectSilentRangesMs(peaks, layer, threshold, minSilenceMs, paddingMs)
        val arr = org.json.JSONArray()
        ranges.forEach { (a, b) -> arr.put(JSONObject().put("startMs", a).put("endMs", b).put("durationMs", b - a)) }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id); put("uri", uri); put("count", ranges.size); put("ranges", arr)
        })
    }
}

class RemoveSilenceTool(private val state: EditorState) : EditorTool() {
    override val name = "remove_silence"
    override val description = "Removes detected silent ranges from a clip by splitting and deleting silent segments. Real timeline mutation."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the layer to edit", required = true),
        ToolArg("threshold", "number", "Silence threshold 0..1 (default 0.03)", required = false),
        ToolArg("minSilenceMs", "integer", "Minimum silence duration in ms (default 400)", required = false),
        ToolArg("paddingMs", "integer", "Padding to keep around speech in ms (default 80)", required = false)
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        val uri = resolveAudioUri(state, layer) ?: return ToolResult(ok = false, error = "No audio/media source found for layer $id")
        val threshold = input.optDouble("threshold", 0.03).toFloat().coerceIn(0f, 1f)
        val minSilenceMs = input.optInt("minSilenceMs", 400).coerceAtLeast(50)
        val paddingMs = input.optInt("paddingMs", 80).coerceAtLeast(0)
        val peaks = decodePeaksCached(uri) ?: return ToolResult(ok = false, error = "Waveform not ready for this media yet. Open/play the clip once, then retry.")
        val ranges = detectSilentRangesMs(peaks, layer, threshold, minSilenceMs, paddingMs).sortedByDescending { it.first }
        if (ranges.isEmpty()) return ToolResult(true, JSONObject().put("layerId", id).put("removed", 0).put("message", "No silence ranges detected"))
        var removed = 0
        var scene = state.scene
        for ((a, b) in ranges) {
            val target = scene.layers.firstOrNull { it.id == id && a >= it.startTime - 5 && b <= it.endTime + 5 }
                ?: scene.layers.firstOrNull { it.id == id } ?: continue
            val aa = kotlin.math.max(a, target.startTime)
            val bb = kotlin.math.min(b, target.endTime)
            if (bb - aa < minSilenceMs) continue
            if (bb < target.endTime - 5) {
                val f = scene.frameAt(bb)
                val t = scene.layers.firstOrNull { it.id == target.id } ?: continue
                if (scene.canSplitAt(t, f)) scene = scene.withSplit(scene.pinnedPath(t).withPinnedClock(), f, app.absentmotion.model.Layer.newId()) ?: scene
            }
            val t2 = scene.layers.firstOrNull { it.id == target.id } ?: continue
            if (aa > t2.startTime + 5) {
                val f = scene.frameAt(aa)
                if (scene.canSplitAt(t2, f)) {
                    val newId = app.absentmotion.model.Layer.newId()
                    scene = scene.withSplit(scene.pinnedPath(t2).withPinnedClock(), f, newId) ?: scene
                    val mid = scene.layers.firstOrNull { it.id == newId }
                    if (mid != null && mid.startTime >= aa - 10 && mid.endTime <= bb + 10) {
                        scene = scene.remove(mid.id)
                        removed++
                        continue
                    }
                }
            }
            val t3 = scene.layers.firstOrNull { it.id == target.id } ?: continue
            if (aa <= t3.startTime + 5 && bb >= t3.endTime - 5) { scene = scene.remove(t3.id); removed++; continue }
            if (aa <= t3.startTime + 5) { scene = scene.update(t3.id) { it.trimmedTo(bb, it.endTime) }; removed++; continue }
            if (bb >= t3.endTime - 5) { scene = scene.update(t3.id) { it.trimmedTo(it.startTime, aa) }; removed++; continue }
        }
        val finalScene = scene
        state.edit(key = "ai-remove-silence-$id") { _ -> finalScene }
        return ToolResult(true, JSONObject().apply { put("layerId", id); put("removed", removed); put("rangesDetected", ranges.size) })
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
 * Content creation: create text, shape, camera, light layers.
 */
class CreateTextLayerTool(private val state: EditorState) : EditorTool() {
    override val name = "create_text_layer"
    override val description = "Creates a new editable text layer at the given position."
    override val args = listOf(
        ToolArg("text", "string", "Text content", required = true),
        ToolArg("x", "number", "Center X position", required = false),
        ToolArg("y", "number", "Center Y position", required = false),
        ToolArg("fontSize", "number", "Font size in pt", required = false),
        ToolArg("font", "string", "Font family (default Roboto)", required = false),
        ToolArg("color", "string", "Text color as #RRGGBBAA or #RRGGBB", required = false),
        ToolArg("align", "string", "Text alignment: left, center, right", required = false),
        ToolArg("durationMs", "number", "Layer duration in ms", required = false),
    )
    override fun run(input: JSONObject): ToolResult {
        val text = input.optString("text", "").takeIf { it.isNotBlank() }
            ?: return ToolResult(ok = false, error = "text is required")
        val id = Layer.newId()
        val startMs = state.timeMs
        val durationMs = input.optInt("durationMs", (state.scene.settings.defaultLayerDuration * 1000.0).toInt())
        val endMs = startMs + durationMs.coerceAtLeast(1000)
        val x = input.optDouble("x", state.scene.width / 2.0).toFloat()
        val y = input.optDouble("y", state.scene.height / 2.0).toFloat()
        val fontSize = input.optDouble("fontSize", 18.0).toFloat()
        val font = input.optString("font", "googlefonts?name=Roboto&weight=400")
        val align = input.optString("align", "left").takeIf { it in listOf("left", "center", "right") } ?: "left"
        val colorStr = input.optString("color", "").takeIf { it.isNotBlank() }
        val color = colorStr?.let { parseColor(it) } ?: 0xFF7F7F7F.toInt()
        val layer = Layer(XmlNode("text", linkedMapOf(
            "id" to "$id",
            "startTime" to "$startMs",
            "endTime" to "$endMs",
            "fillType" to "color",
            "mediaFillMode" to "fill",
            "size" to formatFloats(floatArrayOf(fontSize)),
            "font" to font,
            "wrapWidth" to "512",
            "align" to align,
            "textMetrics" to "pixel",
        ))).withTransform("location", x, y, 0f)
            .withFill("color", color)
            .withContent(text)
        state.edit(key = "ai-create-text-layer") { it.add(layer) }
        state.selectedId = id
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("kind", "text")
            put("startMs", startMs)
            put("endMs", endMs)
        })
    }

    private fun parseColor(c: String): Int {
        return try {
            var hex = c.replace("#", "")
            if (hex.length == 6) hex = "ff" + hex
            java.lang.Long.parseLong(hex, 16).toInt()
        } catch (e: Exception) {
            0xFF7F7F7F.toInt()
        }
    }
}

class CreateShapeLayerTool(private val state: EditorState) : EditorTool() {
    override val name = "create_shape_layer"
    override val description = "Creates a new shape layer (rect, circle, etc.)."
    override val args = listOf(
        ToolArg("shape", "string", "Shape id: .rect, .circle, .line, .triangle, .arc, .plus, etc.", required = true),
        ToolArg("x", "number", "Center X position", required = false),
        ToolArg("y", "number", "Center Y position", required = false),
        ToolArg("width", "number", "Width in px", required = false),
        ToolArg("height", "number", "Height in px", required = false),
        ToolArg("color", "string", "Fill color as #RRGGBBAA or #RRGGBB", required = false),
        ToolArg("durationMs", "number", "Layer duration in ms", required = false),
    )
    override fun run(input: JSONObject): ToolResult {
        val shapeId = input.optString("shape", "").takeIf { it.isNotBlank() }
            ?: return ToolResult(ok = false, error = "shape is required")
        val id = Layer.newId()
        val startMs = state.timeMs
        val durationMs = input.optInt("durationMs", (state.scene.settings.defaultLayerDuration * 1000.0).toInt())
        val endMs = startMs + durationMs.coerceAtLeast(1000)
        val x = input.optDouble("x", state.scene.width / 2.0).toFloat()
        val y = input.optDouble("y", state.scene.height / 2.0).toFloat()
        val w = input.optDouble("width", 200.0).toFloat()
        val h = input.optDouble("height", 200.0).toFloat()
        val colorStr = input.optString("color", "").takeIf { it.isNotBlank() }
        val color = colorStr?.let { parseColor(it) } ?: randomColor()
        val attrs = linkedMapOf(
            "id" to "$id",
            "label" to "$shapeId $id",
            "startTime" to "$startMs",
            "endTime" to "$endMs",
            "fillType" to "color",
            "mediaFillMode" to "fill",
            "s" to shapeId,
        )
        val node = XmlNode("shape", attrs, listOf(
            XmlNode("transform", children = listOf(XmlNode("location", mapOf("value" to formatFloats(floatArrayOf(x, y, 0f)))))),
            XmlNode("fillColor", mapOf("value" to formatColor(color))),
        ))
        state.edit(key = "ai-create-shape-layer") { it.add(Layer(node)) }
        state.selectedId = id
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("kind", "shape")
            put("shape", shapeId)
            put("startMs", startMs)
            put("endMs", endMs)
        })
    }

    private fun parseColor(c: String): Int {
        return try {
            var hex = c.replace("#", "")
            if (hex.length == 6) hex = "ff" + hex
            java.lang.Long.parseLong(hex, 16).toInt()
        } catch (e: Exception) {
            randomColor()
        }
    }

    private fun randomColor(): Int {
        val r = kotlin.random.Random.nextFloat() * 0.3f + 0.35f
        val g = kotlin.random.Random.nextFloat() * 0.3f + 0.35f
        val b = kotlin.random.Random.nextFloat() * 0.3f + 0.35f
        return android.graphics.Color.HSVToColor(floatArrayOf(kotlin.random.Random.nextFloat() * 360f, r, g))
    }
}

class ModifyTextLayerTool(private val state: EditorState) : EditorTool() {
    override val name = "modify_text_layer"
    override val description = "Modifies text layer content, font, size, color or alignment."
    override val args = listOf(
        ToolArg("layerId", "integer", "ID of the text layer", required = true),
        ToolArg("text", "string", "New text content", required = false),
        ToolArg("fontSize", "number", "Font size in pt", required = false),
        ToolArg("font", "string", "Font family", required = false),
        ToolArg("color", "string", "Text color as #RRGGBBAA or #RRGGBB", required = false),
        ToolArg("align", "string", "Text alignment: left, center, right", required = false),
    )
    override fun run(input: JSONObject): ToolResult {
        val id = input.optLong("layerId", -1L)
        val layer = state.scene.layer(id) ?: return ToolResult(ok = false, error = "Layer $id not found")
        if (layer.kind != "text") return ToolResult(ok = false, error = "Layer $id is not a text layer")
        var updated: app.absentmotion.model.Layer = layer
        if (input.has("text")) {
            updated = updated.withContent(input.getString("text"))
        }
        if (input.has("fontSize")) {
            updated = updated.withTextSize(input.getDouble("fontSize").toFloat())
        }
        if (input.has("font")) {
            updated = updated.withFont(input.getString("font"))
        }
        if (input.has("color")) {
            val colorStr = input.getString("color")
            val color = try {
                var hex = colorStr.replace("#", "")
                if (hex.length == 6) hex = "ff" + hex
                java.lang.Long.parseLong(hex, 16).toInt()
            } catch (e: Exception) {
                return ToolResult(ok = false, error = "Invalid color: $colorStr")
            }
            updated = updated.withFill("color", color)
        }
        if (input.has("align")) {
            updated = updated.withTextAlign(input.getString("align"))
        }
        state.edit(key = "ai-modify-text-layer-$id") { it.update(id) { updated } }
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("kind", "text")
        })
    }
}

class CreateCameraLayerTool(private val state: EditorState) : EditorTool() {
    override val name = "create_camera_layer"
    override val description = "Creates a new virtual camera layer."
    override val args = listOf(
        ToolArg("durationMs", "number", "Layer duration in ms", required = false),
        ToolArg("type", "string", "Camera type: perspective or orthographic", required = false),
    )
    override fun run(input: JSONObject): ToolResult {
        val id = Layer.newId()
        val startMs = state.timeMs
        val durationMs = input.optInt("durationMs", (state.scene.settings.defaultLayerDuration * 1000.0).toInt())
        val endMs = startMs + durationMs.coerceAtLeast(1000)
        val type = input.optString("type", "perspective")
        val zoom = state.scene.cameraZoom
        val attrs = linkedMapOf(
            "id" to "$id",
            "label" to "Caméra $id",
            "startTime" to "$startMs",
            "endTime" to "$endMs",
            "type" to type,
        )
        fun value(name: String, v: Float) = XmlNode(name, mapOf("value" to formatFloats(floatArrayOf(v))))
        val node = XmlNode("camera", attrs, listOf(
            XmlNode("transform", children = listOf(XmlNode("location", mapOf("value" to formatFloats(floatArrayOf(state.scene.width / 2f, state.scene.height / 2f, -zoom)))))),
            value("fov", 60f),
            XmlNode("focus-blur", mapOf("enabled" to "false"), listOf(value("strength", 0.5f), value("depth-of-field", zoom / 10), value("distance", zoom))),
            XmlNode("fog", mapOf("enabled" to "false"), listOf(XmlNode("color", mapOf("value" to "#ffffffff")), value("near-z", zoom), value("far-z", zoom * 2))),
        ))
        state.edit(key = "ai-create-camera-layer") { it.add(Layer(node)) }
        state.selectedId = id
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("kind", "camera")
            put("startMs", startMs)
            put("endMs", endMs)
        })
    }
}

class CreateLightLayerTool(private val state: EditorState) : EditorTool() {
    override val name = "create_light_layer"
    override val description = "Creates a new light layer."
    override val args = listOf(
        ToolArg("durationMs", "number", "Layer duration in ms", required = false),
        ToolArg("color", "string", "Light color as #RRGGBBAA or #RRGGBB", required = false),
        ToolArg("intensity", "number", "Light intensity", required = false),
    )
    override fun run(input: JSONObject): ToolResult {
        val id = Layer.newId()
        val startMs = state.timeMs
        val durationMs = input.optInt("durationMs", (state.scene.settings.defaultLayerDuration * 1000.0).toInt())
        val endMs = startMs + durationMs.coerceAtLeast(1000)
        val colorStr = input.optString("color", "#ffffffff")
        val color = try {
            var hex = colorStr.replace("#", "")
            if (hex.length == 6) hex = "ff" + hex
            java.lang.Long.parseLong(hex, 16).toInt()
        } catch (e: Exception) {
            0xFFFFFFFF.toInt()
        }
        val intensity = input.optDouble("intensity", 1.0).toFloat()
        val zoom = state.scene.cameraZoom
        val attrs = linkedMapOf(
            "id" to "$id",
            "label" to "Lumière $id",
            "startTime" to "$startMs",
            "endTime" to "$endMs",
            "type" to "directional",
        )
        val node = XmlNode("light", attrs, listOf(
            XmlNode("transform", children = listOf(XmlNode("location", mapOf("value" to formatFloats(floatArrayOf(state.scene.width / 2f, state.scene.height / 2f, -zoom)))))),
            XmlNode("property", mapOf("name" to "color", "type" to "color", "value" to formatColor(color))),
            XmlNode("property", mapOf("name" to "intensity", "type" to "float", "value" to formatFloats(floatArrayOf(intensity)))),
            XmlNode("property", mapOf("name" to "falloff", "type" to "float", "value" to formatFloats(floatArrayOf(1f)))),
        ))
        state.edit(key = "ai-create-light-layer") { it.add(Layer(node)) }
        state.selectedId = id
        return ToolResult(true, JSONObject().apply {
            put("layerId", id)
            put("kind", "light")
            put("startMs", startMs)
            put("endMs", endMs)
        })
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
            SplitClipTool(state),
            MoveClipTool(state),
            DuplicateClipTool(state),
            DeleteClipTool(state),
            DetectSilenceTool(state),
            RemoveSilenceTool(state),
            // Layer control
            SetLayerVisibilityTool(state),
            SetLayerLockTool(state),
            SetLayerTransformTool(state),
            SetLayerOpacityTool(state),
            // Content creation
            CreateTextLayerTool(state),
            CreateShapeLayerTool(state),
            ModifyTextLayerTool(state),
            CreateCameraLayerTool(state),
            CreateLightLayerTool(state),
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
