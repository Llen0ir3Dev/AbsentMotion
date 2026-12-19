# AbsentMotion — Feature Mapping (Task 003, Phase C2-C3)

This document maps each AbsentMotion feature to its source code location, relevant classes/functions, existing AI tools, missing integration points, platform restrictions, and test coverage.

Status legend (per task definition):
- **Fully implemented and tested**
- **Implemented but not fully tested**
- **Partially exposed**
- **Not yet exposed**
- **Unsupported by original application**
- **Blocked by platform limitations**

---

## Project management

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Project settings (res/FPS/bg) | `model/Scene.kt` | `withSettings`, `withTitle` | None | Write path to EditorState | None | None | Implemented, not tested |
| Bookmarks/markers | `model/Scene.kt` | `withBookmarkToggled`, `withBookmarks` | None | — | None | None | Implemented, not tested |
| Missing media detection | `model/Scene.kt` | `isMissing`, `media(uri)` | None | — | None | None | Implemented, not tested |
| Media relink | `model/Scene.kt` | `replaceMedia` | None | Write path | None | None | Implemented, not tested |

---

## Media management

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Media declaration | `model/Media.kt` | `MediaDeclaration` | `get_project_assets` | URI permission storage | Scoped storage | None | Implemented, not tested |
| Media library | `media/MediaLibrary.kt` | `MediaLibrary` | None | Browse API | Android SAF | None | Implemented, not tested |
| Video library | `media/VideoLibrary.kt` | `VideoLibrary` | None | — | None | None | Implemented, not tested |
| Import assets | `library/Importer.kt` | `Importer` | None | Import API | None | None | Implemented, not tested |
| Authorized folders | `library/MediaAccess.kt` | `MediaAccess` | None | SAF grant flow | Android 10+ scoped storage | None | Implemented, not tested |
| Thumbnails | `ui/editor/VideoThumbnails.kt` | thumbnail gen | None | — | None | None | Implemented, not tested |
| EXIF metadata | `model/ExifMigration.kt` | `exifOrientation` | None | — | None | None | Implemented, not tested |
| 3D model import | `cpp/model.cpp`, `model/ModelLooks.kt` | `modelFolder` | None | Import API | None | None | Implemented, not tested |

---

## Timeline and layers

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Layer CRUD | `model/Scene.kt` | `Layer(node)`, `withTimes`, `movedTo` | `get_clips`, `inspect_selected_clip` | Create/modify APIs | None | None | Implemented, not tested |
| Selection | `editor/EditorState.kt` | `selectedId`, `selected` | `inspect_selected_clip` | — | None | None | Implemented, not tested |
| Multi-selection | `editor/MultiSelect.kt` | `MultiSelect` | None | — | None | None | Implemented, not tested |
| Move/trim | `model/Scene.kt` | `movedClip`, `withTimes` | None | Write API | None | None | Implemented, not tested |
| Split | `editor/SplitActions.kt` | split functions | None | Write API | None | None | Implemented, not tested |
| Duplicate | `model/LayerCopies.kt` | copy functions | None | Write API | None | None | Implemented, not tested |
| Delete | `editor/EditorActions.kt` | delete functions | None | Write API | None | None | Implemented, not tested |
| Reorder | `editor/Reorder.kt` | reorder | None | Write API | None | None | Implemented, not tested |
| Groups/parenting | `model/Scene.kt` | `node["parent"]`, `chain()` | `get_tracks` (kind grouping) | Parenting API | None | None | Implemented, not tested |
| Nested scenes | `model/Scene.kt` | `Layer.nested`, `embedScene` | None | — | None | None | Implemented, not tested |
| Visibility | `model/Layer.kt` | `hidden`, `withHidden` | `get_clips` (hidden field) | Write API | None | None | Implemented, not tested |
| Lock | `model/Layer.kt` | `locked`, `withLock` | `get_clips` (locked field) | Write API | None | None | Implemented, not tested |
| Opacity | `model/Layer.kt` | `opacity` | `layerDetail` (opacity field) | Write API | None | None | Implemented, not tested |

---

## Animation

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Keyframes | `model/Keyframes.kt` | `Keyframe(t, v, e, gen, extra)` | `animatedProps` (count only) | Keyframe write API | None | None | Implemented, not tested |
| Position anim | `model/Layer.kt` | `location`, `withTransform("location")` | `animatedProps` (location) | Write API | None | None | Implemented, not tested |
| Scale anim | `model/Layer.kt` | `scale`, `withTransform("scale")` | `animatedProps` (scale) | Write API | None | None | Implemented, not tested |
| Rotation anim | `model/Layer.kt` | `rotation`, `withRotation` | `animatedProps` (rotation) | Write API | None | None | Implemented, not tested |
| Opacity anim | `model/Layer.kt` | `opacity` | `animatedProps` (opacity) | Write API | None | None | Implemented, not tested |
| Easing | `model/Keyframes.kt` | `Easing`, `NativeEngine.ease` | None | — | None | None | Implemented, not tested |
| Interpolation | `cpp/interpolation.cpp` | `SmoothMode` (Off/Blend/Flow/Ai) | None | — | Native lib | None | Implemented, not tested |
| Speed changes | `model/VideoTiming.kt` | `SpeedRef`, `mediaFill.speed` | None | Write API | None | None | Implemented, not tested |

---

## Effects and transitions

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Effect registry | `effects/EffectCatalog.kt` | `EffectCatalog`, `find`, `listed`, `search` | `list_available_effects` | Parameter discovery | None | None | Implemented, not tested |
| Effect params | `effects/EffectDefinition.kt` | `EffectParam` (id, kind, min, max, step) | None | Schema exposure | None | None | Implemented, not tested |
| Effect ordering | `model/Scene.kt` / XmlNode | `node.children` order | None | Reorder API | None | None | Implemented, not tested |
| Transitions | `model/Motions.kt` | `TransitionKind` | `list_available_transitions` | Apply API | None | None | Implemented, not tested |
| Color correction | `effects/` (sksl JSON) | effect definitions | None | — | None | None | Implemented, not tested |
| Blur/glow/particles | `effects/` + `cpp/effects.cpp` | native effects | None | — | Native lib | None | Implemented, not tested |
| Added effects | `effects/AddedEffects.kt` | `AddedEffectStore` | None | — | None | None | Implemented, not tested |

---

## Cameras and 3D

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Virtual cameras | `model/Scene.kt` | `kind == "camera"`, `defaultCameraId` | None | Camera CRUD API | None | None | Implemented, not tested |
| Multiple cameras | `model/Scene.kt` | `layers.filter { kind == "camera" }` | None | — | None | None | Implemented, not tested |
| Camera position | `model/CameraRig.kt` | `PropRef.Location` | None | Write API | None | None | Implemented, not tested |
| Camera rotation | `model/CameraRig.kt` | `PropRef.Rotation`, `PropRef.Tilt` | None | Write API | None | None | Implemented, not tested |
| Camera FOV | `model/CameraRig.kt` | `CameraFov`, `cameraFovOf` | None | Write API | None | None | Implemented, not tested |
| Camera animation | `model/CameraRig.kt` | `withCameraMove(id, move, fromMs, ms)` | None | Write API | None | None | Implemented, not tested |
| Camera moves | `model/CameraRig.kt` | `CameraMove` (6 types: PushIn, PullOut, Orbit, Pan, DollyZoom, Handheld) | None | — | None | None | Implemented, not tested |
| 3D models | `cpp/model.cpp`, `model/ModelLooks.kt` | model loader | None | Import/manipulate API | None | None | Implemented, not tested |
| Lighting | `cpp/engine.cpp` (renderer) | lighting | None | — | Native lib | None | Partially exposed |
| Fog | — | None | None | — | — | — | Unsupported |

> Camera count: no hard limit in source; `layers.filter { kind == "camera" }` is unbounded.

---

## Audio

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Audio layers | `model/Scene.kt` | kind == "audio" | None | Audio track API | None | None | Implemented, not tested |
| Waveforms | `audio/Waveform.kt` | `Waveform` | None | — | None | None | Implemented, not tested |
| Mixer | `audio/LiveMix.kt`, `audio/OfflineMix.kt` | mix engines | None | — | None | None | Implemented, not tested |
| Volume/pan | `audio/VolumePanel.kt`, `audio/FxRack.kt` | controls | None | Write API | None | None | Implemented, not tested |
| Fades | `audio/` | keyframe-based | None | — | None | None | Implemented, not tested |
| Audio FX | `audio/AudioFx.kt`, `cpp/audio_fx.cpp` | FX rack | None | — | Native lib | None | Implemented, not tested |
| Beat detection | `audio/Beats.kt` | `Beats` | None | — | None | None | Implemented, not tested |
| Beat markers | `editor/BeatLink.kt` | beat links | None | — | None | None | Implemented, not tested |
| Noise reduction | `cpp/deepfilter`, `cpp/denoise_jni.cpp` | denoise JNI | None | — | Native lib | None | Implemented, not tested |
| Voice recording | `audio/Voice.kt`, `ui/editor/RecordSheet.kt` | `Voice` | None | Record API | Microphone permission | None | Implemented, not tested |
| TTS | — | None | None | — | — | — | Unsupported |
| Auto subtitles | `ui/editor/CaptionsSheet.kt` | captions UI | None | Generation API | None | None | Partially exposed |

---

## Motion tracking and advanced

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Motion tracking | `editor/MotionTrack.kt`, `media/ObjectTracker.kt` | `TrackMode`, `ObjectTracker` | None | Track API | None | None | Implemented, not tested |
| Tracking targets | `editor/MotionTrack.kt` | `trackTargets(video)` | None | — | None | None | Implemented, not tested |
| Attach to track | `editor/MotionTrack.kt` | `withTrack(TrackApply, motion)` | None | Write API | None | None | Implemented, not tested |
| Face tracking | `cpp/faces_jni.cpp`, `ui/editor/FaceEditor.kt` | faces JNI | None | — | Native lib | None | Implemented, not tested |
| Background removal | `cpp/inpaint.cpp`, `inpaint.h` | inpaint JNI | None | — | Native lib | None | Implemented, not tested |
| AI interpolation | `cpp/dpdfnet_jni.cpp`, `cpp/interpolation.cpp` | `SmoothMode.Ai` | None | — | Native lib | None | Implemented, not tested |

---

## Rendering and export

| Feature | Source | Classes/Functions | AI tools | Missing integration | Platform | Tests | Status |
|---------|--------|-------------------|----------|---------------------|----------|-------|--------|
| Preview render | `engine/EngineThread.kt`, `ui/editor/Preview.kt` | `setScene`, render loop | None | Frame capture API | None | None | Implemented, not tested |
| Export video | `export/Exporter.kt` | `export(kind=Video, ...)` | None | Progress/cancel API | None | None | Implemented, not tested |
| Export kinds | `export/ExportOptions.kt` | `ExportKind` (8 kinds) | None | — | None | None | Implemented, not tested |
| Resolutions | `export/ExportOptions.kt` | `VideoResolutions` (2160p→180p) | None | — | None | None | Implemented, not tested |
| Codecs/containers | `export/ExportOptions.kt` | `Codec`, `Container` | None | — | None | None | Implemented, not tested |
| Audio export | `export/ExportOptions.kt` | `AudioCodec`, `AudioFormat` | None | — | None | None | Implemented, not tested |
| Progress | `export/Exporter.kt` | `progress: (Float) -> Unit` | None | — | None | None | Implemented, not tested |
| Cancellation | `export/Exporter.kt` | coroutine cancellation | None | — | None | None | Implemented, not tested |

---

## Coverage summary

| Domain | Features discovered | Exposed to AI | Gaps |
|--------|--------------------|---------------|------|
| Project | ~8 | 0 | All write ops missing |
| Media | ~9 | 1 (`get_project_assets`) | Browse, import, relink |
| Timeline/Layers | ~14 | 4 (read-only inspection) | All write ops missing |
| Animation | ~9 | 1 (animatedProps count only) | Keyframe write API missing |
| Effects | ~7 | 1 (`list_available_effects`) | Apply/modify effect API missing |
| Cameras/3D | ~9 | 0 | All camera/3D APIs missing |
| Audio | ~10 | 0 | All audio APIs missing |
| Tracking | ~5 | 0 | All tracking APIs missing |
| Export | ~8 | 0 | All export APIs missing |

**Conclusion:** The current AI foundation (Task 001/002) exposes only **read-only inspection** (7 tools) and **plan generation**. No editing operation (create, modify, delete, animate, apply effect, import, export) is exposed to the AI. This is the gap Phase D-E will close.
