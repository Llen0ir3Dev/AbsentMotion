# AbsentMotion AI — Capability Registry (Task 003)

This registry describes the AI-exposed capabilities currently implemented in the repository. It is a **runtime/tooling registry design + current implementation snapshot**, not a claim that every editor feature is already exposed.

## Registry model (implemented)

Each capability is exposed as an `EditorTool` (`shared/kotlin/app/absentmotion/aiagent/tools/EditorTool.kt`) with:
- unique `name`
- description
- typed args schema (`ToolArg`: name/type/description/required/enum)
- JSON argument validation (`EditorTool.validate`)
- structured result (`ToolResult { ok, data, error }`)

Registries:
- Read-only registry: `buildReadOnlyToolRegistry(...)` (`aiagent/tools/ReadOnlyTools.kt`)
- Read+write registry (Milestone 2 slice): `buildReadWriteToolRegistry(...)` (`aiagent/control/EditorTools.kt`)

## Currently exposed tools (code)

### Read-only
- `inspect_project`
- `get_timeline`
- `get_tracks`
- `get_clips`
- `inspect_selected_clip`
- `get_project_assets`
- `list_available_effects`
- `list_available_transitions`

### Read+write (Milestone 2 slice, real EditorState mutations)
- `inspect_project_settings`
- `modify_project_settings` (title/width/height/fps/bgColor)
- `select_clip` (layerId)
- `trim_clip` (layerId, startTimeMs?, endTimeMs?)
- `move_clip` (layerId, startTimeMs)
- `duplicate_clip` (layerId)
- `delete_clip` (layerId)
- `set_layer_visibility` (layerId, hidden)
- `set_layer_lock` (layerId, lock=all|timing|none)
- `set_layer_transform` (layerId, location?/scale?/rotation?/opacity?/skew?/tilt?)
- `set_layer_opacity` (layerId, opacity)
- `add_keyframe` (layerId, property, value, timeMs?, easing?)
- `inspect_keyframes` (layerId, property)
- `inspect_effect_catalog` (category?)
- `apply_effect` (layerId, effectId, params?)
- `modify_effect_param` (layerId, effectId, paramId, value)
- `undo`
- `redo`
- `ai_snapshot` (label)
- `ai_rollback` (label?)

## Execution model
- Mutations go through `EditorState.edit/update` (editor history / undo-redo integrated).
- `PlanExecutor` executes approved `AiEditPlan.operations` by tool name; stops and rolls back to plan snapshot on unknown tool or failure.
- UI (`AiPanel`) supports manual tool execution and approved plan execution.

## Not yet exposed (see coverage/mapping docs)
- SAF folder browse/import flows, media relink operations
- Keyframe deletion/easing edit tools
- Full effect reorder/remove and full param schema-driven UI
- Camera/3D model/lighting controls
- Audio/motion tracking/export/render control tools
- Autonomous agent loop and visual frame capture/validation
