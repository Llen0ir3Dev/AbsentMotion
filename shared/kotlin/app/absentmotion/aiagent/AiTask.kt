package app.absentmotion.aiagent

import org.json.JSONArray
import org.json.JSONObject

/**
 * Stable, provider-independent states for an editing task.
 */
enum class AiTaskState {
    PENDING,
    PLANNING,
    RUNNING,
    WAITING_FOR_APPROVAL,
    PAUSED,
    INTERRUPTED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class AiTaskStep(
    val id: String,
    val tool: String,
    val args: JSONObject = JSONObject(),
    val reason: String = "",
    val state: AiStepState = AiStepState.PENDING,
    val result: JSONObject? = null,
    val error: String? = null,
    val executedAtMs: Long = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("tool", tool)
        put("args", args)
        put("reason", reason)
        put("state", state.name)
        if (result != null) put("result", result) else put("result", JSONObject.NULL)
        if (error != null) put("error", error) else put("error", JSONObject.NULL)
        put("executedAtMs", executedAtMs)
    }
}

enum class AiStepState { PENDING, RUNNING, COMPLETED, FAILED, SKIPPED }

data class AiTask(
    val id: String,
    val projectId: String,
    val title: String,
    val objective: String,
    val state: AiTaskState = AiTaskState.PENDING,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val model: String = "",
    val provider: String = "",
    val steps: List<AiTaskStep> = emptyList(),
    val completedStepIds: List<String> = emptyList(),
    val failedStepIds: List<String> = emptyList(),
    var pendingStepIndex: Int = 0,
    val currentCheckpoint: String = "",
    val lastError: String? = null,
    val layersTouched: List<Long> = emptyList(),
    val approvalRequired: Boolean = false,
    val destructive: Boolean = false,
    val summary: String = "",
) {
    fun withState(state: AiTaskState): AiTask = copy(state = state, updatedAtMs = System.currentTimeMillis())
    fun withTitle(title: String): AiTask = copy(title = title, updatedAtMs = System.currentTimeMillis())
    fun withObjective(objective: String): AiTask = copy(objective = objective, updatedAtMs = System.currentTimeMillis())
    fun withModel(model: String, provider: String): AiTask =
        copy(model = model, provider = provider, updatedAtMs = System.currentTimeMillis())
    fun withSummary(summary: String): AiTask = copy(summary = summary, updatedAtMs = System.currentTimeMillis())
    fun withError(error: String?): AiTask = copy(lastError = error, updatedAtMs = System.currentTimeMillis())
    fun withCheckpoint(checkpoint: String): AiTask =
        copy(currentCheckpoint = checkpoint, updatedAtMs = System.currentTimeMillis())
    fun withSteps(steps: List<AiTaskStep>): AiTask =
        copy(steps = steps, updatedAtMs = System.currentTimeMillis())
    fun addStep(step: AiTaskStep): AiTask =
        copy(steps = steps + step, updatedAtMs = System.currentTimeMillis())
    fun markStepCompleted(stepId: String, result: JSONObject?): AiTask {
        val newSteps = steps.map { s ->
            if (s.id == stepId) s.copy(state = AiStepState.COMPLETED, result = result, executedAtMs = System.currentTimeMillis()) else s
        }
        val completed = (completedStepIds + stepId).distinct().sorted()
        return copy(
            steps = newSteps,
            completedStepIds = completed,
            pendingStepIndex = (pendingStepIndex + 1).coerceAtMost(steps.size),
            updatedAtMs = System.currentTimeMillis(),
        )
    }
    fun markStepFailed(stepId: String, error: String): AiTask {
        val newSteps = steps.map { s ->
            if (s.id == stepId) s.copy(state = AiStepState.FAILED, error = error, executedAtMs = System.currentTimeMillis()) else s
        }
        val failed = (failedStepIds + stepId).distinct().sorted()
        return copy(steps = newSteps, failedStepIds = failed, lastError = error, updatedAtMs = System.currentTimeMillis())
    }
    fun pendingStep(): AiTaskStep? = steps.getOrNull(pendingStepIndex)?.takeIf { it.state == AiStepState.PENDING }
    fun remainingSteps(): List<AiTaskStep> = steps.filter { it.state != AiStepState.COMPLETED }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("projectId", projectId)
        put("title", title)
        put("objective", objective)
        put("state", state.name)
        put("createdAtMs", createdAtMs)
        put("updatedAtMs", updatedAtMs)
        put("model", model)
        put("provider", provider)
        put("steps", JSONArray().apply { steps.forEach { put(it.toJson()) } })
        put("completedStepIds", JSONArray(completedStepIds))
        put("failedStepIds", JSONArray(failedStepIds))
        put("pendingStepIndex", pendingStepIndex)
        put("currentCheckpoint", currentCheckpoint)
        put("lastError", lastError ?: JSONObject.NULL)
        put("layersTouched", JSONArray().apply { layersTouched.forEach { put(it) } })
        put("approvalRequired", approvalRequired)
        put("destructive", destructive)
        put("summary", summary)
    }

    companion object {
        fun fromJson(json: JSONObject): AiTask {
            val stepsArr = json.optJSONArray("steps") ?: JSONArray()
            val steps = buildList {
                for (i in 0 until stepsArr.length()) {
                    val o = stepsArr.optJSONObject(i) ?: continue
                    add(AiTaskStep(
                        id = o.optString("id", ""),
                        tool = o.optString("tool", ""),
                        args = o.optJSONObject("args") ?: JSONObject(),
                        reason = o.optString("reason", ""),
                        state = AiStepState.valueOf(o.optString("state", "PENDING")),
                        result = o.optJSONObject("result"),
                        error = o.optString("error", "").takeIf { it.isNotBlank() },
                        executedAtMs = o.optLong("executedAtMs", 0),
                    ))
                }
            }
            val completed = buildList {
                val arr = json.optJSONArray("completedStepIds") ?: JSONArray()
                for (i in 0 until arr.length()) add(arr.optString(i, ""))
            }
            val failed = buildList {
                val arr = json.optJSONArray("failedStepIds") ?: JSONArray()
                for (i in 0 until arr.length()) add(arr.optString(i, ""))
            }
            val layers = buildList {
                val arr = json.optJSONArray("layersTouched") ?: JSONArray()
                for (i in 0 until arr.length()) add(arr.optLong(i, -1L))
            }.filter { it >= 0 }
            return AiTask(
                id = json.optString("id", ""),
                projectId = json.optString("projectId", ""),
                title = json.optString("title", ""),
                objective = json.optString("objective", ""),
                state = AiTaskState.valueOf(json.optString("state", "PENDING")),
                createdAtMs = json.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = json.optLong("updatedAtMs", System.currentTimeMillis()),
                model = json.optString("model", ""),
                provider = json.optString("provider", ""),
                steps = steps,
                completedStepIds = completed,
                failedStepIds = failed,
                pendingStepIndex = json.optInt("pendingStepIndex", 0),
                currentCheckpoint = json.optString("currentCheckpoint", ""),
                lastError = json.optString("lastError", "").takeIf { it.isNotBlank() },
                layersTouched = layers,
                approvalRequired = json.optBoolean("approvalRequired", false),
                destructive = json.optBoolean("destructive", false),
                summary = json.optString("summary", ""),
            )
        }
    }
}

data class AiStepStateInfo(
    val state: AiStepState,
    val label: String,
    val color: String,
)

fun AiStepState.toInfo(): AiStepStateInfo = when (this) {
    AiStepState.PENDING -> AiStepStateInfo(this, "En attente", "#9AA0AB")
    AiStepState.RUNNING -> AiStepStateInfo(this, "En cours", "#6DB8FF")
    AiStepState.COMPLETED -> AiStepStateInfo(this, "Terminé", "#5BB4A0")
    AiStepState.FAILED -> AiStepStateInfo(this, "Échec", "#FF8A94")
    AiStepState.SKIPPED -> AiStepStateInfo(this, "Ignoré", "#FFD65C")
}

fun AiTaskState.toInfo(): AiStepStateInfo = when (this) {
    AiTaskState.PENDING -> AiStepStateInfo(AiStepState.PENDING, "En attente", "#9AA0AB")
    AiTaskState.PLANNING -> AiStepStateInfo(AiStepState.PENDING, "Planification", "#6DB8FF")
    AiTaskState.RUNNING -> AiStepStateInfo(AiStepState.RUNNING, "En cours", "#6DB8FF")
    AiTaskState.WAITING_FOR_APPROVAL -> AiStepStateInfo(AiStepState.PENDING, "En attente d'approbation", "#FFD65C")
    AiTaskState.PAUSED -> AiStepStateInfo(AiStepState.PENDING, "En pause", "#FFD65C")
    AiTaskState.INTERRUPTED -> AiStepStateInfo(AiStepState.FAILED, "Interrompu", "#FF8A94")
    AiTaskState.COMPLETED -> AiStepStateInfo(AiStepState.COMPLETED, "Terminé", "#5BB4A0")
    AiTaskState.FAILED -> AiStepStateInfo(AiStepState.FAILED, "Échec", "#FF8A94")
    AiTaskState.CANCELLED -> AiStepStateInfo(AiStepState.SKIPPED, "Annulé", "#9AA0AB")
}
