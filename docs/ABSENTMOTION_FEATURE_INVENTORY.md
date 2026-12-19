# AbsentMotion — Feature Inventory (Task 003, Phase C1)

This document inventories every capability discovered in the AbsentMotion source code (upstream `Comett1225/AbsentMotion`, fork `Llen0ir3Dev/AbsentMotion`, branch `development`). It is based on direct inspection of the repository source, not on third-party descriptions.

Status legend:
- **Implemented & tested** — present in source and covered by tests.
- **Implemented, not fully tested** — present in source, limited or no test coverage.
- **Partially exposed** — present but partial API/UI surface.
- **Not yet exposed** — present in source but not wired to AI tooling.
- **Unsupported** — not present in the original application.
- **Blocked by platform** — present but limited by Android/hardware.

---

## 1. Project management

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Project creation | `shared/kotlin/app/absentmotion/model/Scene.kt` | `Scene.create(title, width, height, fps, bgColor)` | title, width, height, fps, bgColor | Implemented, not fully tested |
| Project settings (resolution, FPS, background) | `Scene.kt` | `withSettings(width, height, fps, bgColor)`, `withTitle` | width, height, fps, bgColor, title | Implemented, not fully tested |
| Project depth/piece order | `Scene.kt` | `withDepthOrder`, `withPieceOrder`, `mixing` | boolean | Implemented, not fully tested |
| Project load/save (XML serialization) | `shared/kotlin/app/absentmotion/model/XmlNode.kt`, `Scene.kt` | `Scene(node)`, `xmlBytes`, `writeUtf8` | XML document | Implemented, not fully tested |
| Project duplication | `Scene.kt` | `Scene(node.copy(...))` (immutable copy) | — | Implemented, not fully tested |
| Project import (Alight/Foreign) | `Scene.kt` | `fromAlight` detection | — | Implemented, not fully tested |
| Bookmarks / markers | `Scene.kt` | `withBookmarkToggled`, `withBookmarks`, `withoutBookmarks`, `bookmarks` | frame, beat | Implemented, not fully tested |
| Missing media detection | `Scene.kt` | `isMissing(uri)`, `media(uri)` | uri | Implemented, not fully tested |
| Media relink / replace | `Scene.kt` | `replaceMedia` (see below) | uri, MediaDeclaration | Implemented, not fully tested |
| Backup / version history | — | None found in source | — | **Unsupported** |

---

## 2. Media management

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Media declaration | `shared/kotlin/app/absentmotion/model/Media.kt` | `MediaDeclaration(value class)` | uri, filename, title, type, size, orientation, width, height, duration, fps | Implemented, not fully tested |
| Media browse / library | `shared/kotlin/app/absentmotion/media/MediaLibrary.kt` | `MediaLibrary` | context | Implemented, not fully tested |
| Video library | `shared/kotlin/app/absentmotion/media/VideoLibrary.kt` | `VideoLibrary` | context, engine | Implemented, not fully tested |
| Import images / video / audio | `shared/kotlin/app/absentmotion/library/Importer.kt` | `Importer` | context | Implemented, not fully tested |
| Multi-file import | `shared/kotlin/app/absentmotion/ui/editor/MediaPicks.kt`, `MediaTab.kt` | UI pickers | — | Implemented, not fully tested |
| Authorized folder access | `shared/kotlin/app/absentmotion/library/MediaAccess.kt` | `MediaAccess` | context, Storage Access Framework | Implemented, not fully tested |
| Thumbnails / previews | `shared/kotlin/app/absentmotion/ui/editor/VideoThumbnails.kt`, `ThumbnailIdentity.kt` | thumbnail generation | — | Implemented, not fully tested |
| Metadata (EXIF) | `shared/kotlin/app/absentmotion/model/ExifMigration.kt`, `Exif.kt` | exifOrientation | tag | Implemented, not fully tested |
| Missing media relink | `Scene.kt` | `isMissing`, `replaceMedia`, `media(uri)` | uri | Implemented, not fully tested |
| Duplicate asset handling | — | None explicit found | — | **Partially exposed** |
| 3D model import | `shared/cpp/model.cpp`, `shared/kotlin/app/absentmotion/model/ModelLooks.kt` | `modelFolder` | context | Implemented, not fully tested |
| Supported 3D formats | `shared/cpp/model.cpp` | model loader | — | **Partially exposed** (inspect formats in C++) |

---

## 3. Timeline and layers

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Layer (clip) creation | `Scene.kt` | `data class Layer(node, t, snap)` | XmlNode | Implemented, not fully tested |
| Layer kinds | `Scene.kt` | `Layer.kget()` = `node.name` (shape, audio, text, camera, embedScene, nullobj) | — | Implemented, not fully tested |
| Layer selection | `shared/kotlin/app/absentmotion/editor/EditorState.kt` | `selectedId`, `selected`, `selectedLayer` | id | Implemented, not fully tested |
| Multi-selection | `shared/kotlin/app/absentmotion/editor/MultiSelect.kt` | `MultiSelect` | — | Implemented, not fully tested |
| Layer move / trim | `Scene.kt` | `movedClip(layer, start, keepEnd)`, `Layer.withTimes(start, end)`, `Layer.movedTo(start)` | startTime, endTime | Implemented, not fully tested |
| Layer split | `shared/kotlin/app/absentmotion/editor/SplitActions.kt` | split functions | — | Implemented, not fully tested |
| Layer duplicate | `shared/kotlin/app/absentmotion/model/LayerCopies.kt` | copy functions | — | Implemented, not fully tested |
| Layer delete | `shared/kotlin/app/absentmotion/editor/EditorActions.kt` | delete functions | — | Implemented, not fully tested |
| Layer ordering / reorder | `shared/kotlin/app/absentmotion/editor/Reorder.kt`, `StructureActions.kt` | reorder functions | — | Implemented, not fully tested |
| Groups & parenting | `Scene.kt` | `Layer.parent` (node["parent"]), `chain()` | parent id | Implemented, not fully tested |
| Nested scenes (embed) | `Scene.kt` | `Layer.nested` (kind == "embedScene"), `withChildren` | Scene | Implemented, not fully tested |
| Layer visibility | `Layer.kt` | `hidden`, `withHidden(hidden)` | boolean | Implemented, not fully tested |
| Layer lock | `Layer.kt` | `locked`, `timingLocked`, `withLock(lock)` | "all" / "timing" / null | Implemented, not fully tested |
| Layer timing / sync | `Layer.kt` | `startTime`, `endTime`, `activeAt(timeMs)` | ms | Implemented, not fully tested |
| Layer blend mode | `Scene.kt` / XmlNode | `node["blendMode"]` | string | Implemented, not fully tested |
| Layer opacity | `Layer.kt` | `opacity`, transform("opacity") | float | Implemented, not fully tested |

---

## 4. Animation

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Keyframes | `shared/kotlin/app/absentmotion/model/Keyframes.kt` | `data class Keyframe(t, v, e, gen, extra)` | t (frame), v (value), easing | Implemented, not fully tested |
| Keyframe CRUD | `Scene.kt` | `withKeyframe`, `withValue`, `withEasing`, `keyframes(ref)` | ref, value, easing | Implemented, not fully tested |
| Position anim | `Layer.kt` | `location`, `withTransform("location", ...)` | x, y, z | Implemented, not fully tested |
| Scale anim | `Layer.kt` | `scale`, `withTransform("scale", ...)` | x, y | Implemented, not fully tested |
| Rotation anim | `Layer.kt` | `rotation`, `withRotation(degrees)` | degrees | Implemented, not fully tested |
| Opacity anim | `Layer.kt` | `opacity`, transform("opacity") | float 0-1 | Implemented, not fully tested |
| Color anim | `Layer.kt` | `fillColor`, `PropRef.FillColor` | color int | Implemented, not fully tested |
| Skew / Tilt | `Layer.kt` | `skew`, `tilt`, `withSkew`, `withTilt` | x, y | Implemented, not fully tested |
| Pivot | `Layer.kt` | `pivot`, `PropRef.Pivot` | x, y, z | Implemented, not fully tested |
| Easing curves | `Keyframes.kt` | `Easing(type, p)`, `NativeEngine.ease` | type, points | Implemented, not fully tested |
| Interpolation | `shared/cpp/interpolation.cpp` | `InterpolationParams`, `SmoothMode` (Off, Blend, Flow, Ai) | divisor, levels, alpha | Implemented, not fully tested |
| Motion paths | `Layer.kt` | `transform("location")` keyframes over time | — | Implemented, not fully tested |
| Animation presets | `effects/EffectDefinition.kt` | `EffectPreset(name, values, keys)` | — | Implemented, not fully tested |
| Speed changes | `shared/kotlin/app/absentmotion/model/VideoTiming.kt` | `SpeedRef`, `RemapRef`, `Layer.mediaFill.speed` | speed float | Implemented, not fully tested |
| Reverse playback | `VideoTiming.kt` | speed negative / retime | — | Partially exposed |
| Freeze frames | — | None explicit | — | **Not yet exposed** |

---

## 5. Effects and transitions

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Effect registry | `shared/kotlin/app/absentmotion/effects/EffectCatalog.kt` | `EffectCatalog(definitions, ...)`, `find(id)`, `listed(category)`, `search(query)` | category, query | Implemented, not fully tested |
| Effect definition | `shared/kotlin/app/absentmotion/effects/EffectDefinition.kt` | `EffectDefinition(id, key, name, category, description, params, ...)` | — | Implemented, not fully tested |
| Effect parameters | `EffectDefinition.kt` | `EffectParam(id, label, kind, default, min, max, step, ...)` | kind ∈ {float, angle, point, wheel, color, switch, choice, text} | Implemented, not fully tested |
| Effect ordering | `Layer.kt` | `node.children` (effect child nodes order) | — | Implemented, not fully tested |
| Effect combinations | `Layer.kt` | multiple `effect` children per layer | — | Implemented, not fully tested |
| Transitions | `shared/kotlin/app/absentmotion/model/Motions.kt` | `TransitionKind` (Crossfade, Slide, Wipe, Zoom, Spin, Blur, Glitch, LightLeak) | kind, dir, overlap | Implemented, not fully tested |
| Filters / color correction | `effects/` (JSON effect definitions) | sksl-based effects | params | Implemented, not fully tested |
| Blur / glow / particles | `effects/` + `shared/cpp/effects.cpp` | native effects | params | Implemented, not fully tested |
| Distortion | `effects/` + `shared/cpp/` | sksl/native effects | params | Implemented, not fully tested |
| Masks | `shared/kotlin/app/absentmotion/model/` (mask nodes in XmlNode) | — | — | Partially exposed |
| Compositing / blend modes | `Layer.kt` / XmlNode | `blendMode`, `depthOrder`, `pieceOrder` | string | Implemented, not fully tested |
| Added effects (user packs) | `AddedEffects.kt` | `AddedEffectStore`, `AddedEffectBundleLimit` | — | Implemented, not fully tested |

---

## 6. Motion graphics and composition

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Text / typography | `shared/kotlin/app/absentmotion/model/Text.kt`, `FontLibrary.kt` | `font`, `fontNames`, `prepareText` | font family, size | Implemented, not fully tested |
| Fonts | `shared/kotlin/app/absentmotion/fonts/FontLibrary.kt` | `FontLibrary` | context | Implemented, not fully tested |
| SVG | `shared/kotlin/app/absentmotion/model/SvgImport.kt` | `SvgImport`, `rootOpacity` | SVG input | Implemented, not fully tested |
| Vector paths | `shared/kotlin/app/absentmotion/model/VectorPaths.kt` | `PathRef`, vector edit | path data | Implemented, not fully tested |
| Shapes | `shared/kotlin/app/absentmotion/model/ShapeCatalog.kt` | `ShapeCatalog` | shape id | Implemented, not fully tested |
| Drawing / pen | `shared/kotlin/app/absentmotion/model/DrawingModel.kt`, `DrawingEditor.kt` | drawing model | strokes | Implemented, not fully tested |
| Masks / clipping masks | `XmlNode.kt` / Layer | mask child nodes | — | Partially exposed |
| Blend modes | `Layer.kt` / XmlNode | `node["blendMode"]` | string | Implemented, not fully tested |
| Layer transformations | `Layer.kt` | `withTransform`, `withRotation`, `withScale`, `withSkew`, `withTilt` | floats | Implemented, not fully tested |

---

## 7. Cameras and 3D

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Virtual camera layers | `Scene.kt` | layers with `kind == "camera"`, `defaultCameraId` | — | Implemented, not fully tested |
| Multiple cameras | `Scene.kt` | `layers.filter { kind == "camera" }` (no hard limit) | — | Implemented, not fully tested |
| Active camera | `Scene.kt` | `defaultCameraId` (first non-hidden camera) | — | Implemented, not fully tested |
| Perspective / orthographic | `CameraRig.kt` | FOV-based projection (`cameraZoomOf`, `cameraFovOf`) | FOV 0.1-179.9° | Implemented, not fully tested |
| Camera position | `CameraRig.kt` | `PropRef.Location` (x, y, z) | floats | Implemented, not fully tested |
| Camera rotation | `CameraRig.kt` | `PropRef.Rotation`, `PropRef.Tilt` | floats | Implemented, not fully tested |
| Camera FOV / zoom | `CameraRig.kt` | `CameraFov`, `cameraFovOf`, `cameraZoomOf` | float | Implemented, not fully animated |
| Camera animation | `CameraRig.kt` | `withCameraMove(id, move, fromMs, ms, clearToMs)` | CameraMove, ms | Implemented, not fully tested |
| Camera move types | `CameraRig.kt` | `CameraMove`: PushIn, PullOut, Orbit, Pan, DollyZoom, Handheld | enum | Implemented, not fully tested |
| Depth of field / focus | `CameraRig.kt` | z-distance based framing (`cameraFrame`) | z | Partially exposed |
| Fog | — | None found in source | — | **Unsupported** |
| 3D model import | `shared/cpp/model.cpp`, `modelFolder` | model loader | model file | Implemented, not fully tested |
| 3D model transform | `shared/cpp/model.cpp` | model node manipulation | — | Partially exposed |
| Materials / textures | `shared/kotlin/app/absentmotion/model/ModelLooks.kt` | model looks | — | Partially exposed |
| Lighting | `shared/cpp/` (engine.cpp rendering) | lighting in renderer | — | Partially exposed |
| Light types | — | None explicit in Kotlin | — | **Partially exposed** |
| 3D effects | `shared/cpp/effects.cpp`, sksl effects | 3D-capable shaders | — | Partially exposed |

> Note on camera count: the source iterates `layers.filter { kind == "camera" }` with no fixed maximum. Multiple virtual cameras are supported; there is no limit of three.

---

## 8. Audio

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Audio layers | `Scene.kt` / `Layer.kt` | kind == "audio", `Layer.mediaFill` | uri, start, end | Implemented, not fully tested |
| Waveforms | `shared/kotlin/app/absentmotion/audio/Waveform.kt` | `Waveform` | audio data | Implemented, not fully tested |
| Audio mixer | `shared/kotlin/app/absentmotion/audio/LiveMix.kt`, `OfflineMix.kt` | mix engines | — | Implemented, not fully tested |
| Volume / panning | `shared/kotlin/app/absentmotion/audio/VolumePanel.kt`, `FxRack.kt` | volume, pan controls | float | Implemented, not fully tested |
| Audio fades | `shared/kotlin/app/absentmotion/audio/` | fade keyframes | — | Implemented, not fully tested |
| Audio effects | `shared/kotlin/app/absentmotion/audio/AudioFx.kt`, `shared/cpp/audio_fx.cpp` | FX rack | — | Implemented, not fully tested |
| Beat detection | `shared/kotlin/app/absentmotion/audio/Beats.kt` | `Beats` | audio | Implemented, not fully tested |
| Beat markers | `shared/kotlin/app/absentmotion/editor/BeatLink.kt`, `BeatMarkerSheet.kt` | beat links | — | Implemented, not fully tested |
| Audio sync | `Beats.kt`, `BeatLinkActions.kt` | synchronization | — | Implemented, not fully tested |
| Noise reduction | `shared/cpp/deepfilter`, `denoise_jni.cpp` | deepfilter, denoise | — | Implemented, not fully tested |
| Voice recording | `shared/kotlin/app/absentmotion/audio/Voice.kt`, `RecordSheet.kt` | `Voice`, recording UI | — | Implemented, not fully tested |
| Text-to-speech | — | None found in source | — | **Unsupported** |
| Automatic subtitles | `shared/kotlin/app/absentmotion/ui/editor/CaptionsSheet.kt` | captions UI | — | Partially exposed |

---

## 9. Motion tracking and advanced tools

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Motion tracking | `shared/kotlin/app/absentmotion/editor/MotionTrack.kt`, `ObjectTracker.kt` | `TrackMode`, `ObjectTracker`, `TrackResult` | points, frames | Implemented, not fully tested |
| Tracking targets | `MotionTrack.kt` | `trackTargets(video)` (excludes audio/camera/ancestors) | Layer | Implemented, not fully tested |
| Attach to tracking | `MotionTrack.kt` | `withTrack(TrackApply, motion)` → keyframes on location/rotation/scale | targetId, rotateScale | Implemented, not fully tested |
| Null object / track target | `MotionTrack.kt` | `trackNull(id, video, at, label)` | — | Implemented, not fully tested |
| Face tracking | `shared/cpp/faces_jni.cpp`, `FaceEditor.kt` | face detection JNI | — | Implemented, not fully tested |
| Background removal | `shared/cpp/inpaint.cpp`, `inpaint.h` | inpainting JNI | — | Implemented, not fully tested |
| Depth | `shared/cpp/depth.cpp`, `depth.h` | depth estimation JNI | — | Implemented, not fully tested |
| AI frame interpolation | `shared/cpp/dpdfnet_jni.cpp`, `interpolation.cpp` | `SmoothMode.Ai`, flow interpolation | — | Implemented, not fully tested |
| Stabilization | `shared/kotlin/app/absentmotion/editor/Stabilize.kt` | stabilize | — | Implemented, not fully tested |

---

## 10. Rendering and export

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Preview render | `shared/kotlin/app/absentmotion/engine/EngineThread.kt`, `Preview.kt` | `EngineThread.setScene`, render loop | scene XML | Implemented, not fully tested |
| Export (video) | `shared/kotlin/app/absentmotion/export/Exporter.kt` | `Exporter.export(kind=Video, ...)` | settings, progress | Implemented, not fully tested |
| Export kinds | `ExportOptions.kt` | `ExportKind`: Video, Package, Frame, FrameAs, Sequence, Gif, Xml, Audio | enum | Implemented, not fully tested |
| Resolutions | `ExportOptions.kt` | `VideoResolutions`: 2160p → 180p | shortSide | Implemented, not fully tested |
| Frame rates | `ExportOptions.kt` | `VideoFrameRates`: 10, 15, 24, 25, 30, 48, 50, 60 | fps | Implemented, not fully tested |
| Codecs | `ExportOptions.kt` | `Codec`: H264, Hevc, Av1, Vp9, Apv, ProRes | mime, bits | Implemented, not fully tested |
| Containers | `ExportOptions.kt` | `Container`: Mp4, Mov, WebM, Mkv | ext, mime | Implemented, not fully tested |
| Audio codecs | `ExportOptions.kt` | `AudioCodec`: Aac, Opus, Pcm | bitrate, rate, channels | Implemented, not fully tested |
| Audio formats | `ExportOptions.kt` | `AudioFormat`: Wav16/24, Flac, M4a, Ogg, Mp3 | — | Implemented, not fully tested |
| Export progress | `Exporter.kt` | `progress: (Float) -> Unit` callback | 0-1 | Implemented, not fully tested |
| Export cancellation | `Exporter.kt` / coroutines | `ensureActive`, `withTimeoutOrNull` | — | Implemented, not fully tested |
| Export errors | `Exporter.kt` | `ExportError`, `formatProblem` | — | Implemented, not fully tested |
| Export destination | `StagedExport.kt`, `ExportTarget.kt` | output URI, MIME | — | Implemented, not fully tested |

---

## 11. AI and advanced native features

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| AI forward / inference | `shared/cpp/ai_forward.h`, `ai_jni.cpp` | AI JNI bridge | — | Implemented, not fully tested |
| Inpainting / background removal | `shared/cpp/inpaint.cpp`, `inpaint.h` | `inpaint` JNI | — | Implemented, not fully tested |
| Depth estimation | `shared/cpp/depth.cpp`, `depth.h` | depth JNI | — | Implemented, not fully tested |
| Frame interpolation (AI) | `shared/cpp/dpdfnet_jni.cpp`, `interpolation.cpp` | `SmoothMode.Ai` | — | Implemented, not fully tested |
| Audio denoise | `shared/cpp/deepfilter`, `denoise_jni.cpp` | denoise JNI | — | Implemented, not fully tested |
| Face detection | `shared/cpp/faces_jni.cpp` | faces JNI | — | Implemented, not fully tested |
| AI effect category | `EffectCatalog.kt` | `PlatformFeatures.ai` → "ai" category | — | Implemented, not fully tested |

---

## 12. UI and editor shell

| Feature | Source location | Classes / functions | Parameters | Status |
|---------|----------------|---------------------|------------|--------|
| Editor state | `shared/kotlin/app/absentmotion/editor/EditorState.kt` | `EditorState` (scene, frame, selectedId, playhead, panels) | — | Implemented, not fully tested |
| Editor screen (Compose) | `shared/kotlin/app/absentmotion/ui/editor/EditorScreen.kt` | `EditorScreen(state, onExit)` | — | Implemented, not fully tested |
| Top bar | `shared/kotlin/app/absentmotion/ui/editor/EditorTopBar.kt` | `EditorTopBar` | — | Implemented, not fully tested |
| Timeline UI | `shared/kotlin/app/absentmotion/ui/editor/Timeline.kt`, `TrackEditor.kt` | timeline rendering | — | Implemented, not fully tested |
| Layer tools | `shared/kotlin/app/absentmotion/ui/editor/LayerTools.kt` | `LayerTools` | — | Implemented, not fully tested |
| Playback control | `shared/kotlin/app/absentmotion/ui/editor/PlayBar.kt`, `PlaybackControl.kt` | play/pause/seek | — | Implemented, not fully tested |
| Preview | `shared/kotlin/app/absentmotion/ui/editor/Preview.kt`, `PreviewMode.kt` | preview rendering | — | Implemented, not fully tested |
| Desk layout | `shared/kotlin/app/absentmotion/ui/adaptive/deskLayout` | desktop/tablet adaptation | — | Implemented, not fully tested |
| AI panel (new) | `shared/kotlin/app/absentmotion/ui/editor/ai/AiPanel.kt` | `AiPanel(state, onClose)` | — | **Implemented (Task 001/002)** |

---

## 13. Capabilities NOT in the original application

| Feature | Status | Notes |
|---------|--------|-------|
| Text-to-speech | **Unsupported** | No TTS implementation found in source |
| Automatic subtitles generation | **Unsupported** | Captions UI exists but no auto-generation |
| Fog (3D) | **Unsupported** | No fog implementation found |
| Hard camera limit (max 3) | **Unsupported** | No limit; `layers.filter { kind == "camera" }` is unbounded |
| Physical device camera capture | **Unsupported** | No CameraX/camera capture in source (virtual cameras only) |
| Project backup / version history | **Unsupported** | No backup mechanism found |
| Duplicate asset detection | **Unsupported** | No duplicate detection found |
| Cloud sync | **Unsupported** | No cloud sync found |
