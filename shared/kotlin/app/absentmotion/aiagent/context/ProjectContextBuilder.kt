package app.absentmotion.aiagent.context

import app.absentmotion.editor.EditorState
import app.absentmotion.model.Layer
import app.absentmotion.model.PropRef
import app.absentmotion.model.Scene
import app.absentmotion.model.keyframes
import org.json.JSONArray
import org.json.JSONObject

class ProjectContextBuilder {

    fun inspectProject(state: EditorState): JSONObject = inspectScene(state.project, selectedId = state.selectedId, currentFrame = state.frame)

    fun inspectScene(scene: Scene, selectedId: Long? = null, currentFrame: Int? = null): JSONObject {
        return JSONObject().apply {
            put("title", scene.title)
            put("width", scene.width)
            put("height", scene.height)
            put("fps", scene.fps)
            put("durationMs", scene.totalTime)
            put("durationFrames", scene.lastFrame)
            put("backgroundColor", scene.bgColor)
            put("depthOrder", scene.depthOrder)
            put("pieceOrder", scene.pieceOrder)
            put("isElement", scene.isElement)
            put("layerCount", scene.layers.size)
            put("bookmarkCount", scene.bookmarks.size)
            put("mediaCount", scene.media.size)
            if (selectedId != null) put("selectedLayerId", selectedId)
            if (currentFrame != null) put("currentFrame", currentFrame)
        }
    }

    fun getMedia(scene: Scene): JSONArray = JSONArray().apply {
        scene.media.forEach { m ->
            put(JSONObject().apply {
                put("uri", m.uri)
                put("type", m.type)
                put("width", m.width)
                put("height", m.height)
                put("duration", m.duration)
            })
        }
    }

    fun getTimeline(scene: Scene): JSONObject = JSONObject().apply {
        put("project", inspectScene(scene))
        put("layers", getClips(scene))
        put("bookmarks", JSONArray().apply { scene.bookmarks.forEach { put(it) } })
    }

    fun getTracks(scene: Scene): JSONArray {
        val grouped = scene.layers.groupBy { it.kind }
        return JSONArray().apply {
            grouped.forEach { (kind, layers) ->
                put(JSONObject().apply {
                    put("kind", kind)
                    put("clipCount", layers.size)
                    put("layerIds", JSONArray().apply { layers.forEach { put(it.id) } })
                })
            }
        }
    }

    fun getClips(scene: Scene): JSONArray = JSONArray().apply {
        scene.layers.forEach { layer -> put(layerSummary(layer, scene.fps)) }
    }

    fun inspectSelectedClip(state: EditorState): JSONObject {
        val layer = state.selected ?: return JSONObject().apply { put("selected", false) }
        return layerDetail(layer, state.scene.fps).apply { put("selected", true) }
    }

    fun layerSummary(layer: Layer, fps: Int): JSONObject = JSONObject().apply {
        put("id", layer.id)
        put("kind", layer.kind)
        put("label", layer.label)
        put("startTimeMs", layer.startTime)
        put("endTimeMs", layer.endTime)
        put("durationMs", (layer.endTime - layer.startTime).coerceAtLeast(0))
        put("startFrame", frameOf(layer.startTime, fps))
        put("endFrame", frameOf(layer.endTime, fps))
        put("hidden", layer.hidden)
        put("locked", layer.locked)
        put("parent", layer.node["parent"]?.toLongOrNull() ?: 0L)
        put("hasEffects", layer.node.children.any { it.name == "effect" })
        put("hasKeyframes", layer.node.hasAnyKeyframes())
        val mediaUri = layer.node["fillImage"] ?: layer.node["fillVideo"] ?: layer.node["src"]
        if (!mediaUri.isNullOrBlank()) put("mediaUri", mediaUri)
    }

    fun layerDetail(layer: Layer, fps: Int): JSONObject = layerSummary(layer, fps).apply {
        put("effects", effectsArray(layer))
        put("animatedProperties", animatedProps(layer))
        put("blendMode", layer.node["blendMode"] ?: "normal")
        put("opacity", layer.opacity)
    }

    fun listAvailableEffects(state: EditorState): JSONArray {
        val catalog = runCatching { state.engine.effects.value }.getOrNull()
        val defs = catalog?.definitions.orEmpty()
        return JSONArray().apply {
            defs.forEach { def ->
                put(JSONObject().apply {
                    put("id", def.id)
                    put("name", def.name)
                    put("category", def.category ?: "")
                    if (def.description.isNotBlank()) put("description", def.description)
                })
            }
        }
    }

    fun listAvailableTransitions(): JSONArray {
        return JSONArray().apply {
            put(JSONObject().apply { put("group", "basic"); put("examples", JSONArray(listOf("Fade", "Crossfade"))) })
            put(JSONObject().apply { put("group", "slide"); put("examples", JSONArray(listOf("Slide Left", "Slide Right", "Slide Up", "Slide Down"))) })
            put(JSONObject().apply { put("group", "zoom_spin"); put("examples", JSONArray(listOf("Zoom In", "Zoom Out", "Spin"))) })
            put(JSONObject().apply { put("group", "blur_light_glitch"); put("examples", JSONArray(listOf("Blur", "Light Leak", "Glitch"))) })
            put("note: transition availability depends on installed motions/presets in the running editor")
        }
    }

    private fun effectsArray(layer: Layer): JSONArray = JSONArray().apply {
        layer.node.children.filter { it.name == "effect" }.forEachIndexed { index, e ->
            put(JSONObject().apply {
                put("index", index)
                put("id", e["id"] ?: "")
                put("name", e["name"] ?: e["id"] ?: "")
                put("visible", e["visible"] != "false")
            })
        }
    }

    private fun animatedProps(layer: Layer): JSONArray = JSONArray().apply {
        val candidates = listOf(
            PropRef.Location to "location",
            PropRef.Scale to "scale",
            PropRef.Rotation to "rotation",
            PropRef.Opacity to "opacity",
            PropRef.Pivot to "pivot",
            PropRef.Tilt to "tilt",
            PropRef.Skew to "skew",
        )
        for ((ref, label) in candidates) {
            val node = layer.element(ref) ?: continue
            val keys = node.keyframes
            if (keys.isNotEmpty()) {
                put(JSONObject().apply {
                    put("property", label)
                    put("keyframeCount", keys.size)
                })
            }
        }
        layer.node.children.filter { it.name == "effect" }.forEachIndexed { idx, effect ->
            effect.children.filter { it.keyframes.isNotEmpty() }.forEach { prop ->
                put(JSONObject().apply {
                    put("property", prop.name)
                    put("effectIndex", idx)
                    put("effectId", effect["id"] ?: "")
                    put("keyframeCount", prop.keyframes.size)
                })
            }
        }
    }

    private fun frameOf(ms: Int, fps: Int): Int = ((ms.toLong() * fps) / 1000L).toInt()

    private fun app.absentmotion.model.XmlNode.hasAnyKeyframes(): Boolean {
        if (children.any { it.name == "kf" }) return true
        return children.any { it.hasAnyKeyframes() }
    }
}
