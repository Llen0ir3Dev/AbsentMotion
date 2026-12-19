# AI Model Discovery (Android)

## Implementation (local/unverified)
- `shared/kotlin/app/absentmotion/aiagent/core/AiModelDiscovery.kt`
- Fetches models from provider endpoint derived from configured chat endpoint (`.../models`).
- Supports JSON shapes with `data[]` or `models[]`; reads `id`, `name`, `context_length`, basic vision metadata when present.
- Wired through `AiAgentService.discoverModels()`.
- AI Settings tab includes "Charger modèles" and tap-to-select.

## Providers targeted
- OpenRouter (`/api/v1/models`)
- xAI (`/v1/models`)
- NVIDIA NIM (`/v1/models`) when endpoint supports OpenAI-compatible model listing.

## Limitations
- No live verification with real API keys.
- Basic error messages only.
- No caching/persistence of discovered model list (selected model is saved in config).
- Provider-specific quirks may require adjustment after live tests.
