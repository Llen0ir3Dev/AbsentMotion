# AbsentMotion AI — Tool Reference

This reference describes the Editor Tools API implemented for Android.

## Design
- Tools are registered in `aiagent/tools/EditorToolRegistry`.
- Each tool has: unique name, description, typed args schema, argument validation, typed `ToolResult`.
- Read-only tools inspect real project state (`Scene` / `EditorState`).
- Write tools (Milestone 2 slice) mutate real editor state through `EditorState.edit/update` (undo/redo supported by editor history).

## Read-only tools

### `inspect_project`
- Args: none.
- Returns project metadata: title, width, height, fps, durationMs, durationFrames, backgroundColor, depthOrder, pieceOrder, isElement, layerCount, bookmarkCount, mediaCount, selectedLayerId?, currentFrame?.

### `get_timeline`
- Args: none.
- Returns project + layers + bookmarks.

### `get_tracks`
- Args: none.
- Returns derived grouping by layer kind (AbsentMotion stores clips as layers).

### `get_clips`
- Args: none.
- Returns clip/layer list with timing/properties.

### `inspect_selected_clip`
- Args: none.
- Returns selected clip details or `{selected:false}`.

### `list_available_effects`
- Args: none.
- Returns effects from running editor effect catalog.

### `list_available_transitions`
- Args: none.
- Returns transition groups/examples available in AbsentMotion.

### `get_project_assets`
- Args: none.
- Returns imported media/assets metadata.

## Read+write tools (Milestone 2 slice)

### `inspect_project_settings`
- Args: none.

### `modify_project_settings`
- Args: `title?` string, `width?` int, `height?` int, `fps?` int, `bgColor?` string (#RRGGBBAA/#RRGGBB).

### `select_clip`
- Args: `layerId` int (required).

### `trim_clip`
- Args: `layerId` int (required), `startTimeMs?` int, `endTimeMs?` int.

### `move_clip`
- Args: `layerId` int (required), `startTimeMs` int (required).

### `duplicate_clip`
- Args: `layerId` int (required).

### `delete_clip`
- Args: `layerId` int (required).

### `set_layer_visibility`
- Args: `layerId` int (required), `hidden` boolean (required).

### `set_layer_lock`
- Args: `layerId` int (required), `lock` string (`all|timing|none`).

### `set_layer_transform`
- Args: `layerId` int (required), `location?` [x,y,z], `scale?` [x,y], `rotation?` number, `opacity?` number, `skew?` [x,y], `tilt?` [x,y].

### `set_layer_opacity`
- Args: `layerId` int (required), `opacity` number (0-1).

### `add_keyframe`
- Args: `layerId` int, `property` string (`location|scale|rotation|opacity|skew|tilt`), `value` string, `timeMs?` int, `easing?` string.

### `inspect_keyframes`
- Args: `layerId` int, `property` string.

### `inspect_effect_catalog`
- Args: `category?` string. Returns effect definitions including params/ranges.

### `apply_effect`
- Args: `layerId` int, `effectId` string, `params?` object.

### `modify_effect_param`
- Args: `layerId` int, `effectId` string, `paramId` string, `value` string.

### `undo` / `redo`
- Args: none. Uses editor history.

### `ai_snapshot` / `ai_rollback`
- Args: `label` string (snapshot) / `label?` string (rollback).

## Validation / errors
- Unknown tool name: `{ok:false,error:"Unknown tool: ..."}`
- Missing required arg / wrong type / unknown arg / invalid enum: `{ok:false,error:"..."}` 
- Tool runtime exception: caught and returned as `{ok:false,error:"..."}`

## Planner integration
- `AiPlanner` accepts only tool names present in the registry passed to it.
- Plan operations are validated with tool arg validation before being marked `Ready`.
- `PlanExecutor` executes approved plans by calling real tools; it stops and rolls back to a plan snapshot on failure/unknown tool.
