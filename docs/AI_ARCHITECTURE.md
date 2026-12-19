# AbsentMotion AI — Architecture (Android foundation, Task 001)

## Status
Initial Android-focused foundation implemented (source-level). No timeline-mutating AI execution yet.

## Goals of this foundation
- Add a provider-agnostic AI layer without modifying the native rendering engine.
- Reuse existing project model (`Scene`/`Layer`/`XmlNode`) and editor state (`EditorState`).
- Expose read-only project context and editor tools.
- Generate validated editing plans (no automatic execution).

## Package layout (new)
- `shared/kotlin/app/absentmotion/aiagent/core/`
  - `AiConfig.kt`: provider/config model (`OpenRouter`, `NVIDIA`, `OpenAI-compatible`), normalization, JSON (secret redaction).
  - `AiModels.kt`: chat messages/requests/responses/tool-call/usage models.
  - `AiProvider.kt`: provider interface + cancellation token.
  - `OpenAiCompatibleProvider.kt`: OpenAI-compatible HTTP implementation (`HttpURLConnection`), JSON body, response parsing, SSE streaming parser, timeout/cancel/error handling.
  - `SecretStore.kt`: Android Keystore AES/GCM secret storage (API key encrypted at rest in app-private prefs).
  - `AiConfigStore.kt`: persists non-secret config in prefs + API key via `SecretStore`.
- `shared/kotlin/app/absentmotion/aiagent/context/ProjectContextBuilder.kt`
  - Read-only extraction from real `Scene`/`EditorState` (project metadata, media, layers/clips, derived track grouping, selected clip details, effects/keyframes summary).
- `shared/kotlin/app/absentmotion/aiagent/tools/`
  - `EditorTool.kt`: typed tool contract, schema, argument validation, safe execution wrapper.
  - `ReadOnlyTools.kt`: read-only tool registry and tools.
- `shared/kotlin/app/absentmotion/aiagent/planner/`
  - `AiPlan.kt`: plan/operation schema + JSON parsing.
  - `AiPlanner.kt`: prompt construction, model call, JSON extraction, plan validation against tool registry.
- `shared/kotlin/app/absentmotion/aiagent/AiAgentService.kt`
  - Orchestrates config, context, tools, ask-model, and plan generation.
- `shared/kotlin/app/absentmotion/ui/editor/ai/AiPanel.kt`
  - Minimal Android editor UI (Compose) for config, inspect context, ask AI, generate plan.

## Integration points (existing code)
- `shared/kotlin/app/absentmotion/editor/EditorState.kt`: added `aiOpen` UI state.
- `shared/kotlin/app/absentmotion/ui/editor/EditorTopBar.kt`: added "AI" entry point (project-level top bar).
- `shared/kotlin/app/absentmotion/ui/editor/EditorScreen.kt`: renders `AiPanel` as overlay when `aiOpen` is true.

## Safety / constraints
- No API keys hardcoded.
- API key stored encrypted via Android Keystore (`SecretStore`); not logged.
- Read-only tools only in this phase.
- Planner validates tool names/args and requires confirmation for destructive ops.
- No arbitrary model-generated code execution.
- No timeline mutation applied by AI in this foundation.

## Known limitations (foundation)
- AI entry point added to the shared top bar (Android editor path); desk-specific bar not modified.
- Plan generation depends on configured external provider/model.
- No automated execution of plan operations yet (by design).
- Build/tests not executed in this container because JVM fails to start (PaX/grsecurity).

## Task 003 extension (Milestone 2 slice)
- Added `aiagent/control/`:
  - `EditorControlApi.kt`: snapshot/rollback helper (`EditorTransaction`) over `EditorState` project XML.
  - `EditorTools.kt`: read+write `EditorTool` implementations for project settings, clip/layer transforms, keyframe inspection/add, effect catalog inspection/apply/param modify, undo/redo.
  - `PlanExecutor.kt`: executes approved `AiEditPlan` operations by tool name; rolls back to snapshot on failure.
- `AiAgentService` exposes read+write registry, tool execution, and plan execution.
- `AiPanel` exposes manual tool execution and approved plan execution.
- Safety model: typed schemas + arg validation + no arbitrary code execution; mutations go through `EditorState.edit/update`; plan execution requires approval and rolls back on failure.
