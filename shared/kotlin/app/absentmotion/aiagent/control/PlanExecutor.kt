package app.absentmotion.aiagent.control

import app.absentmotion.aiagent.planner.AiEditPlan
import app.absentmotion.aiagent.tools.EditorToolRegistry
import app.absentmotion.aiagent.tools.ToolResult
import org.json.JSONArray
import org.json.JSONObject

/**
 * Executes a validated [AiEditPlan] by mapping plan operations to real editor tool calls.
 * First functional "approved plan execution" slice (Milestone 2).
 *
 * Unknown tools are reported as skipped (no fake mutation).
 */
class PlanExecutor(
    private val registry: EditorToolRegistry,
    private val tx: EditorTransaction,
) {
    data class StepExecution(
        val tool: String,
        val ok: Boolean,
        val result: ToolResult?,
        val message: String,
    )

    data class PlanExecutionResult(
        val ok: Boolean,
        val executed: List<StepExecution>,
        val stoppedAt: Int?,
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("ok", ok)
            put("stoppedAt", stoppedAt)
            put("executed", JSONArray().apply {
                executed.forEach { s ->
                    put(JSONObject().apply {
                        put("tool", s.tool)
                        put("ok", s.ok)
                        put("message", s.message)
                        if (s.result != null) put("result", s.result.toJson())
                    })
                }
            })
        }
    }

    fun execute(plan: AiEditPlan, approved: Boolean): PlanExecutionResult {
        if (!approved) {
            return PlanExecutionResult(ok = false, executed = emptyList(), stoppedAt = null)
        }
        val label = "plan:${plan.objective.take(40)}"
        tx.snapshot(label)
        val results = mutableListOf<StepExecution>()
        for ((index, op) in plan.operations.withIndex()) {
            val tool = registry.get(op.tool)
            if (tool == null) {
                results += StepExecution(op.tool, ok = false, result = null, message = "Skipped: unknown tool '${op.tool}'")
                tx.rollbackTo(label)
                return PlanExecutionResult(ok = false, executed = results, stoppedAt = index)
            }
            val res = registry.execute(op.tool, op.args)
            val ok = res.ok
            results += StepExecution(op.tool, ok = ok, result = res, message = if (ok) "Executed" else (res.error ?: "Failed"))
            if (!ok) {
                tx.rollbackTo(label)
                return PlanExecutionResult(ok = false, executed = results, stoppedAt = index)
            }
        }
        return PlanExecutionResult(ok = true, executed = results, stoppedAt = null)
    }
}
