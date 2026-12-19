# AI Pre-release Status (Android)

Branch: `development` (local working changes in progress)  
Scope: Android only

## Current verified baseline
- Latest green CI (Task 003 slice): https://github.com/Llen0ir3Dev/AbsentMotion/actions/runs/50468541293
- Commit: `1fe62624552378e23ea7a42164c1c1ce77741f84`
- Verified: `:app:testFossDebugUnitTest` PASS, `:app:assembleFossDebug` PASS
- APK copied locally: `/sdcard/Download/AbsentMotion-AI-task003-1fe6262-foss-debug.apk`
- SHA-256: `f2dd66fa21307b9f93e8e711f38a6287709022c3a2358fb73ce56bfd2186b7e3`

## Task 006 work started (not fully verified)
### Floating AI UI
- Reworked AI panel into compact opaque tabbed menu (Command / Actions / Style / Settings) in `shared/kotlin/app/absentmotion/ui/editor/ai/AiPanel.kt` (local).
- AI overlay changed to dim background + bottom-end anchored panel in `shared/kotlin/app/absentmotion/ui/editor/EditorScreen.kt` (local).
- Floating AI button changed to compact opaque chip (local).
- Status: implemented in code, not build/UX-verified on device/CI yet.

### Provider / model discovery
- Added `AiModelDiscovery` (`/v1/models` fetch + JSON parse) in `shared/kotlin/app/absentmotion/aiagent/core/AiModelDiscovery.kt` (local).
- `AiAgentService.discoverModels()` added (local).
- Settings UI can load and select discovered models (local).
- Status: partial. No live provider verification performed (no API keys). Error handling is basic.

### Real editing execution
- Existing real tools retained (trim/move/duplicate/delete/transform/keyframe/effect/undo/rollback, plan execution).
- Added `split_clip` tool (local).
- Added `detect_silence` and `remove_silence` tools using waveform peak analysis + real split/delete timeline mutations (local).
- Added quick action "Supprimer les silences (clip sélectionné)".
- Status: implemented in code, not compile/CI/device-verified yet.

## Not complete / not verified
- Full autonomous loop (inspect -> plan -> execute -> verify -> continue) is not fully implemented.
- Chat history/streaming UI not implemented.
- Preview generation/verification tool not implemented.
- Full silence-removal quality/sync across complex multi-track projects not verified.
- Copilot/Autonomous mode policy separation not fully implemented as product behavior.
- Style learning integration into real editing flow not complete (Task 005 files present locally but not integrated/validated).
- NVIDIA/OpenRouter/xAI live discovery/chat not verified with real credentials.
- Android APK for Task 006 not built/verified.

## Acceptance criteria
All Task 006 acceptance criteria remain unverified/incomplete until CI build + device/manual validation confirms behavior.
