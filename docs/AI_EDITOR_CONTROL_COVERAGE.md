# AbsentMotion — AI Editor Control Coverage (Task 003, Phase C3-D)

Coverage of each editor capability by the AI Editor Control API. Statuses reflect the state after Task 002 and before Phase D implementation.

Status legend:
- **Fully implemented and tested** — API + tool + tests exist.
- **Implemented but not fully tested** — API/tool exists, limited tests.
- **Partially exposed** — partial surface (read-only inspection, no write).
- **Not yet exposed** — capability exists in editor but no AI API.
- **Unsupported by original application** — not present in AbsentMotion source.
- **Blocked by platform limitations** — Android permission/hardware limits.

---

## Domain: ProjectControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect project settings | `model/Scene.kt` (`withSettings`, `width/height/fps/bgColor`) | Partial (`inspect_project` read-only) | inspect | Partially exposed |
| Modify project settings | `model/Scene.kt` (`withSettings`) | No | create/modify | Not yet exposed |
| Create project | `model/Scene.kt` (`Scene.create`) | No | create | Not yet exposed |
| Duplicate project | `model/Scene.kt` (immutable copy) | No | duplicate | Not yet exposed |
| Import/export project (XML) | `model/XmlNode.kt` (`xmlBytes`, `writeUtf8`) | No | import/export | Not yet exposed |
| Bookmarks/markers | `model/Scene.kt` (`withBookmarkToggled`) | No | create/modify/remove | Not yet exposed |
| Missing media detection | `model/Scene.kt` (`isMissing`) | Partial (`inspect_project` mediaCount) | inspect | Partially exposed |

## Domain: FileBrowserControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Browse authorized folders | `library/MediaAccess.kt` (`MediaAccess`) | No | inspect | Not yet exposed |
| Browse subfolders | `library/MediaAccess.kt` | No | inspect | Not yet exposed |
| Filter supported media | `library/MediaAccess.kt` | No | inspect | Not yet exposed |
| Multi-file selection | `ui/editor/MediaPicks.kt` | No | select | Not yet exposed |
| Persistent URI permissions | `library/MediaAccess.kt` (SAF) | No | grant/revoke | Not yet exposed |
| Permission revocation | Android SAF | No | revoke | Not yet exposed |

## Domain: MediaLibraryControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect media assets | `model/Media.kt` (`MediaDeclaration`) | Partial (`get_project_assets`) | inspect | Partially exposed |
| Import media | `library/Importer.kt` (`Importer`) | No | create | Not yet exposed |
| Detect missing media | `model/Scene.kt` (`isMissing`) | Partial | inspect | Partially exposed |
| Relink media | `model/Scene.kt` (`replaceMedia`) | No | modify | Not yet exposed |
| Thumbnails/previews | `ui/editor/VideoThumbnails.kt` | No | inspect | Not yet exposed |

## Domain: TimelineControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect timeline | `model/Scene.kt` (`layers`, `totalTime`, `fps`) | Partial (`get_timeline`, `get_tracks`, `get_clips`) | inspect | Partially exposed |
| Create layer/clip | `model/Scene.kt` (`Layer`, `withMedia`) | No | create | Not yet exposed |
| Modify layer/clip | `model/Layer.kt` (`withTimes`, `movedTo`) | No | modify | Not yet exposed |
| Delete layer/clip | `editor/EditorActions.kt` | No | remove | Not yet exposed |
| Reorder layers | `editor/Reorder.kt` | No | reorder | Not yet exposed |
| Select layer | `editor/EditorState.kt` (`selectedId`) | Partial (`inspect_selected_clip`) | select | Partially exposed |

## Domain: ClipControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect clip | `model/Layer.kt` (`startTime`, `endTime`, `label`, `kind`) | Partial (`get_clips`, `inspect_selected_clip`) | inspect | Partially exposed |
| Trim clip | `model/Layer.kt` (`withTimes`) | No | modify | Not yet exposed |
| Move clip | `model/Scene.kt` (`movedClip`) | No | modify | Not yet exposed |
| Duplicate clip | `model/LayerCopies.kt` | No | duplicate | Not yet exposed |
| Split clip | `editor/SplitActions.kt` | No | create/remove | Not yet exposed |
| Set visibility | `model/Layer.kt` (`withHidden`) | No | modify | Not yet exposed |
| Set lock | `model/Layer.kt` (`withLock`) | No | modify | Not yet exposed |

## Domain: LayerControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect layer properties | `model/Layer.kt` (transform, opacity, fill) | Partial (`layerDetail`, `animatedProps`) | inspect | Partially exposed |
| Set position | `model/Layer.kt` (`withTransform("location")`) | No | modify/animate | Not yet exposed |
| Set scale | `model/Layer.kt` (`withTransform("scale")`) | No | modify/animate | Not yet exposed |
| Set rotation | `model/Layer.kt` (`withRotation`) | No | modify/animate | Not yet exposed |
| Set opacity | `model/Layer.kt` | No | modify/animate | Not yet exposed |
| Set blend mode | XmlNode (`blendMode`) | No | modify | Not yet exposed |
| Parenting | `model/Scene.kt` (`node["parent"]`) | No | modify | Not yet exposed |

## Domain: AnimationControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect keyframes | `model/Keyframes.kt` (`keyframes(ref)`) | Partial (`animatedProps` count only) | inspect | Partially exposed |
| Create keyframe | `model/Scene.kt` (`withKeyframe`, `withValue`) | No | create | Not yet exposed |
| Modify keyframe | `model/Scene.kt` (`withValue`) | No | modify | Not yet exposed |
| Remove keyframe | `model/Scene.kt` | No | remove | Not yet exposed |
| Set easing | `model/Keyframes.kt` (`withEasing`) | No | modify | Not yet exposed |
| Speed change | `model/VideoTiming.kt` (`SpeedRef`) | No | modify | Not yet exposed |

## Domain: EffectsControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| List effects | `effects/EffectCatalog.kt` (`definitions`, `search`) | Partial (`list_available_effects`) | inspect | Partially exposed |
| Discover effect params | `effects/EffectDefinition.kt` (`EffectParam`) | No | inspect | Not yet exposed |
| Apply effect to layer | `model/Layer.kt` (`node.children` + `effect` child) | No | create | Not yet exposed |
| Modify effect param | `model/Layer.kt` (`withElement(PropRef.effect...)`) | No | modify | Not yet exposed |
| Reorder effects | `model/Layer.kt` (effect children order) | No | reorder | Not yet exposed |
| Remove effect | `model/Layer.kt` | No | remove | Not yet exposed |
| List transitions | `model/Motions.kt` (`TransitionKind`) | Partial (`list_available_transitions`) | inspect | Partially exposed |
| Apply transition | `model/Motions.kt` | No | create | Not yet exposed |

## Domain: CameraControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| List cameras | `model/Scene.kt` (`kind == "camera"`, `defaultCameraId`) | No | inspect | Not yet exposed |
| Select camera | `model/Scene.kt` (`defaultCameraId`) | No | select | Not yet exposed |
| Camera position | `model/CameraRig.kt` (`PropRef.Location`) | No | modify/animate | Not yet exposed |
| Camera rotation | `model/CameraRig.kt` (`PropRef.Rotation/Tilt`) | No | modify/animate | Not yet exposed |
| Camera FOV | `model/CameraRig.kt` (`CameraFov`) | No | modify/animate | Not yet exposed |
| Animate camera | `model/CameraRig.kt` (`withCameraMove`) | No | animate | Not yet exposed |
| Camera move types | `model/CameraRig.kt` (`CameraMove`: 6 types) | No | — | Not yet exposed |

## Domain: Scene3DControl / ModelControl / LightingControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Import 3D model | `cpp/model.cpp`, `model/ModelLooks.kt` | No | create | Not yet exposed |
| Inspect model | `model/ModelLooks.kt` | No | inspect | Not yet exposed |
| Transform model | `cpp/model.cpp` | No | modify/animate | Not yet exposed |
| Materials/textures | `model/ModelLooks.kt` | No | modify | Not yet exposed |
| Lighting | `cpp/engine.cpp` (renderer) | No | create/modify | Not yet exposed |
| Fog | — | No | — | Unsupported |

## Domain: AudioControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Inspect audio layers | `model/Scene.kt` (kind == "audio") | No | inspect | Not yet exposed |
| Volume/pan | `audio/VolumePanel.kt`, `audio/FxRack.kt` | No | modify | Not yet exposed |
| Audio effects | `audio/AudioFx.kt`, `cpp/audio_fx.cpp` | No | modify | Not yet exposed |
| Beat detection | `audio/Beats.kt` | No | inspect | Not yet exposed |
| Voice record | `audio/Voice.kt` | No | create | Microphone permission |

## Domain: MotionTrackingControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Track motion | `editor/MotionTrack.kt` (`TrackMode`, `ObjectTracker`) | No | create | Not yet exposed |
| Attach layer to track | `editor/MotionTrack.kt` (`withTrack`) | No | modify | Not yet exposed |
| Face tracking | `cpp/faces_jni.cpp` | No | inspect | Not yet exposed |
| Background removal | `cpp/inpaint.cpp` | No | modify | Not yet exposed |

## Domain: PreviewControl / RenderingControl / ExportControl

| Capability | Source | Exposed to AI | Operations | Status |
|------------|--------|---------------|------------|--------|
| Preview frame | `engine/EngineThread.kt` (`setScene`) | No | inspect | Not yet exposed |
| Export video | `export/Exporter.kt` (`export(kind=Video)`) | No | create | Not yet exposed |
| Export settings | `export/ExportOptions.kt` (codecs, containers, resolutions) | No | configure | Not yet exposed |
| Export progress | `export/Exporter.kt` (`progress` callback) | No | inspect | Not yet exposed |
| Export cancellation | `export/Exporter.kt` (coroutine cancel) | No | cancel | Not yet exposed |

---

## Overall coverage

| Domain | Capabilities | Exposed | % exposed |
|--------|-------------|---------|-----------|
| ProjectControl | 7 | 1 (partial) | 14% |
| FileBrowserControl | 6 | 0 | 0% |
| MediaLibraryControl | 5 | 1 (partial) | 20% |
| TimelineControl | 7 | 4 (partial) | 57% |
| ClipControl | 7 | 3 (partial) | 43% |
| LayerControl | 7 | 2 (partial) | 29% |
| AnimationControl | 6 | 1 (partial) | 17% |
| EffectsControl | 8 | 2 (partial) | 25% |
| CameraControl | 7 | 0 | 0% |
| Scene3D/Model/Lighting | 5 | 0 | 0% |
| AudioControl | 7 | 0 | 0% |
| MotionTrackingControl | 4 | 0 | 0% |
| Preview/Render/Export | 6 | 0 | 0% |
| **Total** | **75** | **13 (partial)** | **~17%** |

**Next step (Phase D):** Implement the Editor Control API starting with ProjectControl, MediaLibraryControl, TimelineControl, ClipControl, LayerControl, and AnimationControl — the first functional editing slice (Milestone 2).
