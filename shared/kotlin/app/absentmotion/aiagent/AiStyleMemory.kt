package app.absentmotion.aiagent

import android.content.Context
import app.absentmotion.aiagent.style.EditingStyleProfile
import app.absentmotion.aiagent.style.StyleProfileStore
import app.absentmotion.aiagent.style.StylePreference
import org.json.JSONObject

/**
 * Integrates editing style learning into the agent.
 *
 * Style memory is local, user-controllable, and NOT model training. It is
 * structured preference memory used to influence planning decisions.
 * Explicit user instructions always override learned preferences.
 */
class AiStyleMemory(private val context: Context) {
    private val store = StyleProfileStore(context)

    fun load(): EditingStyleProfile = store.load()
    fun save(profile: EditingStyleProfile) = store.save(profile)
    fun reset() = store.reset()
    fun isEnabled(): Boolean = store.load().learningEnabled
    fun setEnabled(enabled: Boolean) {
        val profile = store.load()
        store.save(profile.copy(learningEnabled = enabled))
    }

    /**
     * Get style preferences relevant to a task category, as a compact string
     * suitable for injection into an AI prompt.
     */
    fun preferencesFor(category: String, projectId: String? = null): List<StylePreference> {
        val profile = store.load()
        if (!profile.learningEnabled) return emptyList()
        return profile.preferences.filter { p ->
            (p.category == category || p.category == "general") &&
                (p.scope == "global" || p.projectId == projectId) &&
                !p.userLocked || p.confidence > 0.5f
        }.sortedByDescending { it.confidence }
    }

    /**
     * Inject style preferences into a plan context JSON for the model.
     */
    fun injectIntoContext(context: JSONObject, category: String, projectId: String? = null) {
        val prefs = preferencesFor(category, projectId)
        if (prefs.isEmpty()) return
        val arr = JSONArray()
        prefs.forEach { p ->
            arr.put(JSONObject().apply {
                put("key", p.key)
                put("value", p.value)
                put("confidence", p.confidence)
                put("category", p.category)
            })
        }
        context.put("stylePreferences", arr)
    }

    /**
     * Record a user correction to a suggestion. This updates preference
     * confidence and stores the correction for future learning.
     */
    fun recordCorrection(
        projectId: String,
        category: String,
        originalSuggestion: String,
        userChange: String,
        preferenceKey: String? = null,
    ) {
        val profile = store.load()
        val correction = app.absentmotion.aiagent.style.LearnedCorrection(
            id = "corr_${System.currentTimeMillis()}",
            projectId = projectId,
            timestampMs = System.currentTimeMillis(),
            originalSuggestion = originalSuggestion,
            userChange = userChange,
            finalResult = userChange,
            category = category,
            preferenceKey = preferenceKey,
        )
        val updated = profile.copy(
            corrections = profile.corrections + correction,
            updatedAtMs = System.currentTimeMillis(),
        )
        // Adjust preference confidence based on correction
        val updatedPrefs = profile.preferences.map { p ->
            if (p.key == preferenceKey && preferenceKey != null) {
                p.copy(confidence = (p.confidence * 0.5f).coerceIn(0f, 1f))
            } else p
        }
        store.save(updated.copy(preferences = updatedPrefs))
    }

    fun exportJson(): String = store.exportJson()
    fun restoreFromJson(raw: String) = store.restoreFromJson(raw)
}
