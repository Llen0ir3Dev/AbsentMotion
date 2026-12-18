package app.absentmotion.aiagent.planner

import org.json.JSONArray
import org.json.JSONObject

data class PlannedOperation(
    val tool: String,
    val args: JSONObject = JSONObject(),
    val reason: String = "",
    val requiresConfirmation: Boolean = false,
    val destructive: Boolean = false,
)

data class AiEditPlan(
    val objective: String,
    val summary: String = "",
    val projectContext: JSONObject = JSONObject(),
    val operations: List<PlannedOperation> = emptyList(),
    val assumptions: List<String> = emptyList(),
    val risks: List<String> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("objective", objective)
        put("summary", summary)
        put("projectContext", projectContext)
        put("operations", JSONArray().apply {
            operations.forEach { op ->
                put(JSONObject().apply {
                    put("tool", op.tool)
                    put("args", op.args)
                    put("reason", op.reason)
                    put("requiresConfirmation", op.requiresConfirmation)
                    put("destructive", op.destructive)
                })
            }
        })
        put("assumptions", JSONArray(assumptions))
        put("risks", JSONArray(risks))
    }

    companion object {
        fun fromJson(json: JSONObject): AiEditPlan {
            val ops = json.optJSONArray("operations") ?: JSONArray()
            val operations = buildList {
                for (i in 0 until ops.length()) {
                    val o = ops.optJSONObject(i) ?: continue
                    add(
                        PlannedOperation(
                            tool = o.optString("tool", "").trim(),
                            args = o.optJSONObject("args") ?: JSONObject(),
                            reason = o.optString("reason", ""),
                            requiresConfirmation = o.optBoolean("requiresConfirmation", false),
                            destructive = o.optBoolean("destructive", false),
                        )
                    )
                }
            }
            return AiEditPlan(
                objective = json.optString("objective", "").trim(),
                summary = json.optString("summary", ""),
                projectContext = json.optJSONObject("projectContext") ?: JSONObject(),
                operations = operations,
                assumptions = jsonArrayToStrings(json.optJSONArray("assumptions")),
                risks = jsonArrayToStrings(json.optJSONArray("risks")),
            )
        }

        private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }
    }
}

data class PlanValidationResult(val valid: Boolean, val errors: List<String> = emptyList())
