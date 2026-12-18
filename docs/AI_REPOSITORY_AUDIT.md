# AbsentMotion AI — Repository Audit (Phase 0)

Date: 2026-12-17  
Repository audited: `https://github.com/Comett1225/AbsentMotion` (cloned locally for inspection)  
Audited commit/workspace state: local clone at `/root/absm/repo` (shallow clone, default branch contents at time of clone)

This audit is based on direct inspection of source files, build scripts, docs, and tests in the repository. No AI features were implemented.

## 1. Scope and method

Inspected (verified by reading files):
- Top-level docs: `README.md`, `CONTRIBUTING.md`, `NOTICE`, `THIRD_PARTY_NOTICES.md`, `docs/BUILD.md`, `docs/RELEASE_PLAN.md`, `docs/TOOLS.md`, `docs/ALIGHT_COMPATIBILITY.md`
- Build/config: `settings.gradle.kts`, `build.gradle.kts`, `android/build.gradle.kts`, `gradle.properties`, `shared/cpp/CMakeLists.txt`, `pc/build.gradle.kts`, `.github/workflows/build.yml`, `.github/workflows/pages.yml`, `version.properties`
- Shared Kotlin core: `shared/kotlin/app/absentmotion/model/*`, `editor/*`, `engine/*`, `ai/*`, `audio/*`, `export/*`, `media/*`, `effects/*`, `library/*`, `ui/editor/*` (selected key files)
- Native engine: `shared/cpp/engine.h`, `shared/cpp/engine.cpp` (entry points), `shared/cpp/scene.h`, `shared/cpp/scene.cpp` (presence/roles), `shared/cpp/jni.cpp`, `shared/cpp/effects.cpp/.h`, `shared/cpp/audio_dsp.*`, `shared/cpp/model.cpp`, `shared/cpp/frames.h`
- Android entry points: `android/src/main/kotlin/app/absentmotion/MainActivity.kt` (presence), `ImportActivity.kt`, `engine/EngineThread.kt`, `android/src/main/AndroidManifest.xml`
- Tests/tools: `android/src/test/kotlin/app/absentmotion/*` (test inventory), `tools/check.sh`, `tools/*` scripts

## 2. Architecture overview

### 2.1 Product/platform shape
AbsentMotion is a motion-graphics/video editor (not an AI agent app). It is a Kotlin/Compose UI + C++ rendering engine project with Android as the primary packaged app and desktop targets present.

- Platforms/folders: `android/` (Gradle app module `:app`), `shared/` (shared Kotlin UI/logic, shared C++ engine, assets), `pc/` (desktop shared), `macos/`, `windows/`, `linux/`, `ios/`.
- Shared assets and strings live under `shared/assets/`.
- Third-party/native deps are under `third_party/` (notably `whisper.cpp`, `ncnn`, `rnnoise`, vendored patches; Skia is fetched by script, not vendored in repo).

### 2.2 Build system (verified)
- Gradle Kotlin DSL root (`settings.gradle.kts`): single included module `:app` mapped to `android/`.
- Android app (`android/build.gradle.kts`): `com.android.application`, Kotlin Compose plugin, `compileSdk=37`, `minSdk=33`, `targetSdk=37`, NDK `30.0.16248370`, CMake `3.31.6`, native build from `../shared/cpp/CMakeLists.txt`, `arm64-v8a` default (`amAbi=x86_64` supported). Flavors include `foss`/`compat`/`compat32` (and x86_64 variants per BUILD.md/scripts).
- Native engine is built via CMake (`shared/cpp/CMakeLists.txt`) and links Skia outputs from `third_party/skia/out/...` (see `docs/BUILD.md`).
- CI (`.github/workflows/build.yml`) builds unsigned foss/compat APKs on Ubuntu, runs `tools/build_skia.sh`, `./gradlew :app:assemble...`, `tools/apk_check.py`, `tools/api_floor.py`.

### 2.3 Runtime architecture (verified)
- **UI/state layer (Kotlin, shared):** Compose editor UI (`ui/editor/*`) drives `EditorState` (`editor/EditorState.kt`).
- **Project model (Kotlin, shared):** `Scene`/`Layer` are lightweight wrappers over `XmlNode` (`model/Scene.kt`, `model/XmlNode.kt`, `model/Keyframes.kt`, etc.). The project is fundamentally an XML scene graph.
- **Editing operations (Kotlin, shared):** split across `editor/*Actions.kt` and model helpers (trim/split/move/keyframe/effect/group/etc.). Mutations produce new `Scene`/`Layer` nodes and are committed through `EditorState.edit()` / gesture APIs.
- **Native renderer/engine (C++):** `am::Engine` (`shared/cpp/engine.h/.cpp`) owns scene rendering, media frame upload, interpolation/mosh/trail, hit testing, bounds/matrix queries, export frame rendering. Skia Graphite(Vulkan)/Ganesh(GL) backends.
- **JNI bridge:** `shared/cpp/jni.cpp` exposes `NativeEngine` methods (`nativeCreate`, `nativeSetScene`, `nativeSetSceneFile`, render/attach/detach/media/effect methods, etc.).
- **Android engine thread:** `android/src/main/kotlin/app/absentmotion/engine/EngineThread.kt` (class present) bridges UI to native engine/surface lifecycle (EditorState depends on it).

## 3. Core data model and project format

### 3.1 Scene/Layer model (verified)
- `model/Scene.kt`:
  - `value class Scene(val node: XmlNode)`; layers are child nodes with names in `LAYER_TAGS` (`shape`, `text`, `drawing`, `embedScene`, `camera`, `audio`, `nullobj`, `model`, `light`).
  - Scene metadata in XML attrs: `title`, `width`, `height`, `fps`, `bgcolor`, `totalTime`, `depthOrder`, `depthSort` (piece order), `amver`, `amplatform`, etc.
  - `Scene.parse(xml/reader)` parses XML into `Scene`; `toXml()/writeXml()/savedNode()` serialize.
  - `create()` sets defaults (`amver=NATIVE_AMVER`, `am=app.absentmotion`, `amplatform`).
  - Media declarations are `<media ...>` children (`MediaDeclaration`).
  - IDs are long IDs (`Layer.newId()`), uniqueness enforced (`withUniqueLayerIds()`).
- `model/Keyframes.kt`:
  - Keyframes are `<kf t="..." v="..." e="..." ...>` child nodes.
  - `PropRef` addresses animated targets by kind: `Transform` (location/scale/pivot/rotation/skew/tilt/opacity), `Child` (fillColor), `Property` (shape/text/etc.), `Effect(index,name)`.
  - Easing parsed from text (`Easing.parse`), supports linear/cubicBezier/cyclic/random/bounce/step/elasticStep (+ prefixes like reverse/local); evaluation uses local cubic solver and `NativeEngine.ease` fallback for non-cubic cases.
  - Value interpolation/blending via `valueAt()` / `blend()`; links/loops handled (`valueLink`, `loop`, `loopPause`).
- `model/XmlNode.kt` (present, used everywhere) is the generic XML DOM used for lossless-ish round-tripping of scene/layer/property nodes.

### 3.2 Project persistence (verified)
- `library/ProjectStore.kt`:
  - Stores projects as XML files under `filesDir/projects/<id>.xml`.
  - Maintains in-memory/indexed `ProjectInfo` cache (`projects.index`), thumbnail/media size tracking, version snapshots (`ProjectVersions`), recovery/damaged-project handling.
  - `load(id)` reads/parses scene, resolves linked elements (`withLinkedElements`), applies compatibility normalization (`withSlowestSpeeds()`).
  - `save()`/write paths use atomic write helpers (in same file area; used by restore/save flows).
  - Media stored in project media dirs; URI remap helpers exist (`mapMediaUris`, `mediaUris`, `storedMediaUris`).
- Project package/export/import related logic exists in export/library/media packages (`Exporter.kt`, `library/*`, `media/MediaLibrary.kt`).

### 3.3 Undo/redo (verified)
- `editor/EditorState.kt` contains `EditHistory`:
  - Snapshot-based undo/redo stacks of `Scene` (`Entry(scene, note)`), max `MAX_UNDO = 200`.
  - Supports gesture coalescing by edit key (`edit(key, next, note)`), `endGesture()`, `cancelGesture()`, `amend()`, `forget()`.
  - `EditorState.edit()` applies changes to focused scene/group, commits via history, updates engine scene (`engine.setScene(...)` path through `apply()`), tracks canUndo/canRedo and history notes.
  - Undo/redo methods exposed (`undo()`, `redo()`), history notes shown in UI.
- This is a strong existing foundation for an AI tool layer (all mutations should go through EditorState/scene operations to preserve undo/history semantics).

## 4. Editor/UI structure

### 4.1 Main editor composition (verified)
- `ui/editor/EditorScreen.kt` is the main editor composable.
  - Owns playback lifecycle integration, preview panel, color picker, camera, captions/record sheets, tool panels, effect browser, presets, split/smooth-slowmo hosts, beat marker/link sheets.
  - Uses `EditorState` as the central state object.
  - Handles back navigation via `state.stepBack()` and panel state.
- UI is large and modular: `ui/editor/panels/*`, `effects/*`, timeline/audio/transform/crop/camera subcomponents (`AudioTimeline.kt`, `TransformPanel.kt`, `CropOverlay.kt`, etc.).
- Desktop/tablet adaptations exist (`desk/*`, `adaptive/*`, `DeskWorkspace`, `LocalWide`).

### 4.2 Editor state responsibilities (verified)
- `editor/EditorState.kt` holds: root/focused scene, group navigation, selection/multiselect, playhead/frame/time, panel/mode state, gesture/layer-point/editing modes, export/camera/captions/record UI state, AI tool state integration points, history notes, engine and store references.
- `EditorState` also carries project settings (`AppSettings`), project saver/store, and feature gating (`Tier`/platform features are used elsewhere).

## 5. Rendering and native engine

### 5.1 Native engine API (verified)
- `shared/cpp/engine.h` defines `am::Engine` interface:
  - lifecycle/info/failure: `Make`, `info`, `failed`
  - surface attach/detach/timing
  - scene load: `setScene(xml, keepHeld)`, `setScene(istream, keepHeld)`
  - effects: `loadEffect(xml)`
  - media: `setPicture`, `setVideoFrame`, `interpolateVideo`, `moshStart/moshFrame`, `videoTrail*`
  - rendering: `renderScene` (editor preview), `renderFrame` (export), `renderBuffer`, `still`, `previewStill`
  - queries/helpers: `layerQuad`, `propertyNumbers`, `layerMatrix`, `layerBounds`, `modelJoints`, `hitTest`, `shapeIcon`, `layerOutline`
  - resource mgmt: `releaseBuffers`, `trim`, `forgetHeld`, `setTrailBudget`
- `engine.cpp` implements these (e.g. `setScene`, `renderScene`, `renderFrame`, interpolation) and contains backend selection (`Graphite` Vulkan / `Ganesh` GL) per BUILD.md and code structure.

### 5.2 Scene/evaluation model (native, verified by headers)
- `shared/cpp/scene.h` defines native-side scene structures mirroring project concepts: `Keyframe`, `Anim`, `Property`, `LayerEffect`, `Layer`, camera/light/text/path/stroke/mask/retiming/sprite structures, `Sight`, etc.
- Animation evaluation supports easing, links, loops, value access (`Anim::get`).
- Layer contains timing, transform, effects, geometry/media/text/model/camera/light data and runtime state.

### 5.3 JNI / Kotlin bridge (verified)
- `shared/cpp/jni.cpp` maps Java `app.absentmotion.engine.NativeEngine` native methods to engine calls (`nativeCreate`, `nativeSetScene`, `nativeSetSceneFile`, attach/detach, render, media, etc.).
- Kotlin engine package (`shared/kotlin/app/absentmotion/engine/`) contains `SceneFile.kt` (temp scene file/bytes handling, size cap logic), `PreviewView.kt` (preview view model/scale fix), `RenderStats.kt`, `TextTime.kt`.
- Android `engine/EngineThread.kt` is the runtime owner used by editor.

## 6. Timeline/audio/video/export capabilities

### 6.1 Timeline editing (verified)
- Scene/layer operations exist as Kotlin model/editor helpers: add/remove/reorder/move, trim/split/duplicate/copy-paste structures, group/embed scene handling, parent/path relationships, visibility/lock/label, bookmarks.
- Keyframe operations: add/toggle/remove/update keyframes, value-at-time evaluation, easing assignment, loop/pause handling (`model/Keyframes.kt`), stretch/retime helpers.
- Effects/animation: effect definitions and effect stack manipulation (`model/Effects.kt`, `editor/*`, `effects/*`), transitions/motions/presets assets and UI.
- Text/drawing/shape/vector/model/camera subsystems are present as dedicated model/editor/ui modules.

### 6.2 Audio (verified)
- `audio/Beats.kt`: substantial beat analysis implementation (BPM/periodicity/confidence, waveform/envelopes, hit picking, beat grid tracking, band modes) with streaming analysis support.
- `audio/AudioFx.kt`, `FxRack.kt`, `Waveform.kt`, `AudioClip.kt`, `OfflineMix.kt`, `DeviceAudio.kt`, `Voice.kt`, etc. indicate audio clip/effect/mix/recording support.
- `editor/BeatLink.kt` and `editor/BeatLinkActions.kt` + `ui/editor/BeatLinkSheet.kt` indicate existing beat-driven animation/linking feature.
- Export audio mixing path exists (`export/Exporter.kt` uses `ExportAudio.mixFor` / `OfflineMix`).

### 6.3 Media/video (verified)
- `media/` includes `VideoDecoder.kt`, `DecodedFrames.kt`, `VideoMetadata.kt`, `VideoSources.kt`, `MediaReader.kt`, `MotionTracker.kt`, `ObjectTracker.kt`, `FaceDetector.kt`, `Gif*`, etc.
- Native side includes interpolation/mosh/trail (`engine.h`), frame helpers (`frames.h`), GL/Vulkan image handling.
- Video timing/retime concepts exist (`model/VideoTiming.kt`, `model/SpeedCurve.kt`, `Retiming` in native scene).

### 6.4 Export/render (verified)
- `export/Exporter.kt` orchestrates export kinds (video/audio/gif/frame/sequence/xml/package), progress/cancellation/storage checks/verification, uses `EngineThread` export session and audio mix.
- Supporting export modules: `ExportOptions.kt`, `ExportTarget.kt`, `Muxers.kt`, `Matroska.kt`, `GifWriter.kt`, `SizeEstimate.kt`, `ThermalMonitor.kt`, etc.
- Native engine supports offscreen frame rendering (`renderFrame`, `renderBuffer`, `still/previewStill`).

## 7. Existing AI features (important for non-duplication)

There is already an `ai/` package (`shared/kotlin/app/absentmotion/ai/`) with media-processing AI tools, not an LLM project-editing agent.

Verified files/classes:
- `AiTools.kt`: orchestrates AI actions on selected layers (`Background`, `Noise`, `Video` bg removal, `Smooth` slowmo, `Enhance`, `Reverse`, `Remove` object, `Split` layers). Handles progress/cancel/risk gating/tier/model download/setup dialogs and applies resulting media/layer marks.
- `AiEnhance.kt`: upscale/sharpen/face-enhance options (Real-ESRGAN-style model choices), tiling/face detection/blending.
- Other AI/media-ML modules: `AiModels.kt`, `AiNative.kt`, `AiVideo.kt`, `AiSmooth.kt`, `AiSound.kt`, `Captions.kt`, `NoiseReduction.kt`, `VideoBackground.kt`, `ObjectRemoval.kt`, `SplitLayers.kt`, `ClipReverse.kt`, `ClipSmooth.kt`, `BestCutout.kt`, `MatteRefine.kt`, `BundledModels.kt`.
- Native AI support exists (`shared/cpp/ai_jni.cpp`, `absent_bg*`, `faces/*`, `deepfilter/*`, `dpdfnet/*`, `inpaint.*`, ncnn/whisper integrations per build/docs).

Implication: "AI" naming already exists in codebase for model-based media tools. New agentic LLM features must be named/structured to avoid confusion and must reuse existing editor/media capabilities where appropriate.

## 8. Extension points for AbsentMotion AI (recommended)

### 8.1 Safest integration boundary (recommended)
Create a new agent/tooling layer in shared Kotlin that operates on `EditorState`/`Scene` through explicit operations, not by direct UI poking or ad-hoc XML mutation.

Why this fits the codebase:
- `Scene` is immutable-value-over-XML with many existing mutation helpers.
- `EditorState.edit()` already centralizes history, group focus, engine refresh, notes, and gesture semantics.
- Existing actions are already expressed as scene transforms (`withSplits`, `withTrims`, keyframe/effect helpers, etc.).

### 8.2 Concrete extension points (verified)
- **State/command entry:** `editor/EditorState.kt` (add AI copilot/agent state, task tracking, cancellation hooks, approval gates; expose read-only inspection + controlled mutations).
- **Editor UI host:** `ui/editor/EditorScreen.kt` and panel system (`EditorPanel` enum in EditorState) for AI Copilot / Autonomous mode panels.
- **Project/media inspection:** `library/ProjectStore.kt`, `model/Scene.kt`/`MediaDeclaration`, `media/VideoMetadata.kt` / decoders / waveform/beat analysis.
- **Timeline operations:** reuse existing model/editor actions (`EditorActions.kt`, `SplitActions.kt`, `TrackActions.kt`, `KeyframeCopy.kt`, `BeatLinkActions.kt`, etc.).
- **Audio analysis:** reuse `audio/Beats.kt` and existing beat-link markers (`BeatLink.kt`, `AudioTimeline.kt`).
- **Preview/export:** `EngineThread`/engine `previewStill`/`renderFrame` and `export/Exporter.kt` for validation previews/exports.
- **Existing AI media tools:** expose selected capabilities as agent tools (captions, background removal, smooth, noise reduction) via wrappers around `ai/*` when useful, but keep them separate from LLM orchestration.

### 8.3 Suggested module placement (adapted to this repo)
The repo is not currently modularized by Gradle features; code is package-based under `shared/kotlin/app/absentmotion/`.
Recommended package-level modules (Phase 1+), minimal structural churn:

- `shared/kotlin/app/absentmotion/aiagent/core/` (provider/model abstraction, requests, cancellation, settings)
- `shared/kotlin/app/absentmotion/aiagent/planner/` (plan schema, validation)
- `shared/kotlin/app/absentmotion/aiagent/tools/` (Editor Tools API adapters over EditorState/Scene)
- `shared/kotlin/app/absentmotion/aiagent/vision/` (frame sampling/scene detection/indexing)
- `shared/kotlin/app/absentmotion/aiagent/audio/` (higher-level audio analysis wrappers over Beats/Waveform)
- `shared/kotlin/app/absentmotion/aiagent/eval/` (timeline/render checks)
- `shared/kotlin/app/absentmotion/aiagent/ui/` (chat/progress/plan UI)

Avoid placing LLM-agent code into existing `ai/` media-tool classes except for narrow interop adapters; keep "media ML tools" and "LLM editor agent" distinct.

## 9. Risks and constraints

### 9.1 Technical risks
- **XML scene complexity/losslessness:** Scene is XML with many node types/attrs; blind rewrites can break compatibility. Must use existing node/model helpers and preserve unknown data.
- **Undo/history integrity:** AI edits must commit through `EditorState` history/gesture APIs; bypassing them will break undo/redo and UI consistency.
- **Threading:** Engine calls and media decoding have threading constraints (`EngineThread`, native engine). Tool layer must marshal to correct threads.
- **Performance/memory on Android:** video/frame analysis can OOM; engine and decoder already manage caches. Agent must sample frames, cache, and avoid loading full videos.
- **Large codebase / tight coupling:** editor behavior is spread across many action/UI files; duplicate logic risk is high.
- **Existing `ai` package name collision:** can confuse future maintenance; naming/documentation discipline needed.
- **Native build dependency (Skia):** full local builds require Skia/NDK setup; CI/scripts exist but environment may be heavy.

### 9.2 Product/safety/privacy constraints (must preserve)
- No automatic upload of user media.
- External providers should receive only minimal necessary data and require explicit user action for media/frame sharing.
- Offline editing must remain functional without AI network connectivity.
- Destructive operations require confirmation and must be undoable where possible.
- No project-destroying silent behavior; preserve original format/compatibility.

## 10. Recommended implementation order (for next phases)

1. **Phase 1 (foundation):** add docs/plan scaffolding, confirm build commands for targeted modules, create agent package namespace and feature flags without touching editor behavior.
2. **Phase 2 (Editor Tools API):** read-only inspection tools first (`inspect_project`, `get_timeline`, `get_clips`, `get_project_assets`, metadata). Then small reversible mutating tools mapped to existing EditorState/model operations with validation + undo.
3. **Phase 3 (AI Core):** provider abstraction (OpenAI-compatible), model config, request cancellation, logging/cost tracking, no media upload by default.
4. **Phase 4 (Copilot):** chat UI + planner that emits validated tool calls; dry-run/plan preview.
5. **Phase 5 (Video/audio intelligence):** metadata/frame sampling/scene detection + wrappers over existing `Beats.kt`/waveform/media readers; cache/index.
6. **Phase 6 (Autonomous agent):** bounded state machine (understand→analyze→plan→validate→execute→preview→evaluate→correct) with checkpoints/cancel.
7. **Phase 7 (Evaluation):** timeline/render/export checks and self-correction loops.
8. **Phase 8/9:** UI polish, performance tuning, release validation.

## 11. Files of highest importance for future work

- Project/model: `shared/kotlin/app/absentmotion/model/Scene.kt`, `Keyframes.kt`, `XmlNode.kt`, `Effects.kt`, `Media.kt`, `VideoTiming.kt`
- Editor core: `shared/kotlin/app/absentmotion/editor/EditorState.kt`, `EditorActions.kt`, `SplitActions.kt`, `TrackActions.kt`, `BeatLinkActions.kt`
- Engine bridge: `shared/kotlin/app/absentmotion/engine/SceneFile.kt`, `android/src/main/kotlin/app/absentmotion/engine/EngineThread.kt`, `shared/cpp/jni.cpp`, `shared/cpp/engine.h/.cpp`, `shared/cpp/scene.h/.cpp`
- Existing AI/media ML (reuse/don't duplicate): `shared/kotlin/app/absentmotion/ai/*`
- Audio: `shared/kotlin/app/absentmotion/audio/Beats.kt`, `Waveform.kt`
- Export: `shared/kotlin/app/absentmotion/export/Exporter.kt`
- Persistence: `shared/kotlin/app/absentmotion/library/ProjectStore.kt`
- UI entry: `shared/kotlin/app/absentmotion/ui/editor/EditorScreen.kt`

## 12. Audit conclusion

The repository is a mature, XML-scene-based video editor with a shared Kotlin UI/model layer and a native Skia C++ engine. It already contains on-device AI media tools, but no LLM-driven copilot/autonomous editing agent. The safest path is to add a new agent layer that uses a validated Editor Tools API over existing `Scene`/`EditorState` operations, preserving undo/redo, project format, and offline/local-first behavior.
