# AbsentMotion AI — Tool Reference (Foundation)

This reference describes the initial read-only Editor Tools API implemented for Android.

## Design
- Tools are registered in `aiagent/tools/EditorToolRegistry`.
- Each tool has: unique name, description, typed args schema, argument validation, typed `ToolResult`.
- Current tools are read-only and inspect real project state (`Scene` / `EditorState`).

## Tools

### `inspect_project`
- Purpose: Return current project metadata.
- Args: none.
- Returns: `{ok:true,data:{title,width,height,fps,durationMs,durationFrames,backgroundColor,depthOrder,pieceOrder,isElement,layerCount,bookmarkCount,mediaCount,selectedLayerId?,currentFrame?}}`

### `get_timeline`
- Purpose: Return timeline state (project + layers + bookmarks).
- Args: none.
- Returns: `{ok:true,data:{project:{...},layers:[...],bookmarks:[...]}}`

### `get_tracks`
- Purpose: Derived track-like grouping by layer kind (AbsentMotion stores clips as layers, not separate track objects).
- Args: none.
- Returns: `{ok:true,data:[{kind,clipCount,layerIds:[...]}]}`

### `get_clips`
- Purpose: List all clips/layers with basic timing/properties.
- Args: none.
- Returns: `{ok:true,data:[{id,kind,label,startTimeMs,endTimeMs,durationMs,startFrame,endFrame,hidden,locked,parent,hasEffects,hasKeyframes,mediaUri?}]}`

### `inspect_selected_clip`
- Purpose: Detailed info for currently selected clip/layer.
- Args: none.
- Returns: `{ok:true,data:{selected:false}}` or detailed clip object including `effects[]` and `animatedProperties[]`.

### `list_available_effects`
- Purpose: List effects from the running editor effect catalog.
- Args: none.
- Returns: `{ok:true,data:[{id,name,category,description?}]}` (may be empty if catalog not loaded yet).

### `list_available_transitions`
- Purpose: Approximate transition groups/examples available in AbsentMotion.
- Args: none.
- Returns: JSON array with transition groups/examples and a note (runtime motion/preset availability may vary).

### `get_project_assets`
- Purpose: List imported media/assets metadata from the project.
- Args: none.
- Returns: `{ok:true,data:[{uri,type,width,height,duration}]}`

## Validation / errors
- Unknown tool name: `{ok:false,error:"Unknown tool: ..."}`
- Missing required arg: `{ok:false,error:"Missing required argument: ..."}`
- Wrong type/unknown arg/invalid enum: `{ok:false,error:"..."}` 
- Tool runtime exception: caught and returned as `{ok:false,error:"..."}`

## Planner integration
- `AiPlanner` accepts only tool names present in the registry.
- Plan operations are validated with tool arg validation before being marked `Ready`.
- Destructive operations must set `requiresConfirmation=true` (validation rule).
- The foundation does **not** execute plan operations.
