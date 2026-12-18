package app.absentmotion.aiagent.core

import android.content.Context
import org.json.JSONObject

class AiConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("ai_agent", Context.MODE_PRIVATE)
    private val secrets = SecretStore(context)

    fun load(): AiProviderConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return AiProviderConfig()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return AiProviderConfig()
        val key = secrets.getSecret(SecretStore.API_KEY)
        return AiProviderConfig.fromJson(json, apiKey = key)
    }

    fun save(config: AiProviderConfig) {
        val normalized = config.normalized()
        prefs.edit().putString(KEY_CONFIG, normalized.toJson(includeSecret = false).toString()).apply()
        secrets.putSecret(SecretStore.API_KEY, normalized.apiKey)
    }

    fun clearApiKey() {
        secrets.clear(SecretStore.API_KEY)
    }

    companion object {
        private const val KEY_CONFIG = "provider_config"
    }
}
