# AI Provider Integration (Android)

## Current providers
- OpenRouter (default endpoint `https://openrouter.ai/api/v1/chat/completions`)
- NVIDIA NIM (`https://integrate.api.nvidia.com/v1/chat/completions`)
- Generic OpenAI-compatible endpoint

## Implementation
- Chat: `shared/kotlin/app/absentmotion/aiagent/core/OpenAiCompatibleProvider.kt` (OpenAI-compatible chat completions + SSE parsing).
- Config storage: `AiConfigStore` (SharedPreferences + SecretStore for API key).
- Model discovery: `AiModelDiscovery` (separate `/models` fetch).

## Security
- No hardcoded API keys.
- API key stored via SecretStore; config JSON stores non-secret fields.
- No project media upload by provider integration code.

## Limitations
- No live verification against NVIDIA/OpenRouter/xAI with real keys in this environment.
- Streaming not wired to UI.
- xAI uses OpenAI-compatible endpoint path but has not been live-tested.
