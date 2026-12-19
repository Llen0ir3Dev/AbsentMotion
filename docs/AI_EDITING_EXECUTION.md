# AI Editing Execution (Android)

## Real execution path
`AiPanel`/command -> `AiAgentService.plan()` -> `AiPlanner` (JSON plan) -> `PlanExecutor` -> `EditorToolRegistry` -> `EditorState.edit/update` mutations.

## Implemented real tools (current codebase + local Task 006 changes)
- Project: inspect/modify settings
- Clip: select, trim, split, move, duplicate, delete
- Layer: visibility, lock, transform, opacity
- Animation: add keyframe, inspect keyframes
- Effects: inspect catalog, apply effect, modify effect param
- AI control: undo, redo, snapshot, rollback
- Audio/silence (local): detect_silence, remove_silence (waveform peak based)

## Safety
- PlanExecutor snapshots before plan execution and rolls back on failure.
- Destructive operations can be marked by tools/plan metadata.

## Limitations
- No autonomous observe/replan loop yet.
- Silence removal is waveform-threshold based; quality depends on audio source and thresholds.
- No preview render tool/result artifact.
- Not CI/device-verified for Task 006 local changes.
