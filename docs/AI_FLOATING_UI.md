# AI Floating UI (Android)

## Current implementation (Task 006, local/unverified)
- Entry point: floating `AI` chip in editor (`shared/kotlin/app/absentmotion/ui/editor/EditorScreen.kt`), shown when AI panel is closed.
- Panel: compact opaque tabbed menu (`Commande / Actions / Style / Réglages`) in `shared/kotlin/app/absentmotion/ui/editor/ai/AiPanel.kt`.
- Presentation: dim scrim behind panel + bottom-end anchored panel; tap outside closes.
- Design intent: opaque readable surface, minimal clutter, no full-screen technical dump.

## Known gaps
- Not device-verified on phone/tablet.
- No animations/state persistence beyond Compose state.
- No streaming chat history UI.
