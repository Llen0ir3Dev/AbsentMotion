package app.absentmotion.aiagent.tools

import app.absentmotion.aiagent.context.ProjectContextBuilder
import app.absentmotion.editor.EditorState
import org.json.JSONObject

class InspectProjectTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "inspect_project"
    override val description = "Returns current project metadata (title, dimensions, fps, duration, selection, counts). Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.inspectProject(state))
}

class GetTimelineTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "get_timeline"
    override val description = "Returns the current timeline state including project metadata, layers/clips, and bookmarks. Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.getTimeline(state.scene))
}

class GetTracksTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "get_tracks"
    override val description = "Returns a derived track-like grouping of layers by kind. AbsentMotion stores clips as layers; this is a read-only convenience view."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.getTracks(state.scene))
}

class GetClipsTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "get_clips"
    override val description = "Returns all clips/layers in the current scene with timing and basic properties. Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.getClips(state.scene))
}

class InspectSelectedClipTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "inspect_selected_clip"
    override val description = "Returns detailed information about the currently selected clip/layer, including effects and animated properties. Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.inspectSelectedClip(state))
}

class ListAvailableEffectsTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "list_available_effects"
    override val description = "Lists effects available in the running editor catalog. Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.listAvailableEffects(state))
}

class ListAvailableTransitionsTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "list_available_transitions"
    override val description = "Lists transition groups/examples available in AbsentMotion (approximate runtime catalog). Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.listAvailableTransitions())
}

class GetProjectAssetsTool(private val state: EditorState, private val ctx: ProjectContextBuilder) : EditorTool() {
    override val name = "get_project_assets"
    override val description = "Returns imported project media/assets metadata. Read-only."
    override fun run(input: JSONObject): ToolResult = ToolResult(true, ctx.getMedia(state.project))
}

fun buildReadOnlyToolRegistry(state: EditorState, ctx: ProjectContextBuilder = ProjectContextBuilder()): EditorToolRegistry {
    return EditorToolRegistry(
        listOf(
            InspectProjectTool(state, ctx),
            GetTimelineTool(state, ctx),
            GetTracksTool(state, ctx),
            GetClipsTool(state, ctx),
            InspectSelectedClipTool(state, ctx),
            ListAvailableEffectsTool(state, ctx),
            ListAvailableTransitionsTool(state, ctx),
            GetProjectAssetsTool(state, ctx),
        )
    )
}
