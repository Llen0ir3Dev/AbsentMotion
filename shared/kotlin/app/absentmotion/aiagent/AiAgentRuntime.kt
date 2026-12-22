package app.absentmotion.aiagent

import app.absentmotion.aiagent.control.EditorTransaction
import app.absentmotion.aiagent.control.buildReadWriteToolRegistry
import app.absentmotion.aiagent.core.AiCancellationToken
import app.absentmotion.aiagent.core.AiConfigStore
import app.absentmotion.aiagent.core.AiProvider
import app.absentmotion.aiagent.core.OpenAiCompatibleProvider
import app.absentmotion.aiagent.planner.AiEditPlan
import app.absentmotion.aiagent.planner.AiPlanResult
import app.absentmotion.aiagent.planner.AiPlanner
import app.absentmotion.editor.EditorState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Agent runtime that drives the persistent editing agent.
 *
 * The runtime is provider-independent: it persists task state, plans and tool
 * results locally, and reconstructs context from the actual editor state on
 * every step. Switching providers/models changes the reasoning engine, not the
 * working environment.
 *
 * Execution loop:
 *   inspect -> plan -> execute -> verify -> repeat until objective achieved
 */
class AiAgentRuntime(
    private val state: EditorState,
    private val scope: CoroutineScope,
    private val configStore: AiConfigStore,
    private val taskStore: AiTaskStore,
    private val providerFactory: () -> AiProvider = { OpenAiCompatibleProvider() },
) {
    private val provider = providerFactory()

    /**
     * Start a new task or resume an existing one.
     */
    fun startOrResumeTask(
        projectId: String,
        objective: String,
        title: String? = null,
        model: String? = null,
        providerName: String? = null,
    ): AiTask {
        val existing = taskStore.tasksForProject(projectId)
            .firstOrNull { it.state != AiTaskState.COMPLETED && it.state != AiTaskState.CANCELLED }
            ?.takeIf { it.objective == objective }
        return if (existing != null) {
            existing.withTitle(title ?: existing.title)
                .withObjective(objective)
                .withState(AiTaskState.PLANNING)
                .also { taskStore.save(it) }
        } else {
            val id = "ai_task_${System.currentTimeMillis()}"
            val config = configStore.load()
            val task = AiTask(
                id = id,
                projectId = projectId,
                title = title ?: objective.take(60),
                objective = objective,
                state = AiTaskState.PLANNING,
                model = model ?: config.model,
                provider = providerName ?: config.provider.name,
            )
            taskStore.save(task)
            task
        }
    }

    /**
     * Execute one step of the agent loop. Suspends while planning/executing.
     * Returns the updated task.
     */
    suspend fun executeStep(task: AiTask): AiTask {
        return when (task.state) {
            AiTaskState.PLANNING -> planStep(task)
            AiTaskState.RUNNING -> executeOneStep(task)
            AiTaskState.WAITING_FOR_APPROVAL, AiTaskState.PAUSED, AiTaskState.INTERRUPTED -> task
            AiTaskState.COMPLETED, AiTaskState.FAILED, AiTaskState.CANCELLED, AiTaskState.PENDING -> task
        }
    }

    private suspend fun planStep(task: AiTask): AiTask {
        val config = configStore.load()
        val context = AiProjectContextBuilder.build(state, task.projectId)
        val tx = EditorTransaction(state)
        val tools = buildReadWriteToolRegistry(state, tx)
        val planner = AiPlanner(provider)
        val planContext = JSONObject().apply {
            put("project", context.toJson())
            put("availableTools", JSONObject().apply {
                tools.names().forEach { name ->
                    val tool = tools.get(name)!!
                    put(name, JSONObject().apply {
                        put("description", tool.description)
                        put("args", tool.schema().parameters)
                    })
                }
            })
        }

        val result = withContext(Dispatchers.IO) {
            planner.plan(task.objective, config, planContext, tools, AiCancellationToken())
        }

        return when (result) {
            is AiPlanResult.Ready -> {
                val steps = result.plan.operations.mapIndexed { index, op ->
                    AiTaskStep(
                        id = "step_${System.currentTimeMillis()}_$index",
                        tool = op.tool,
                        args = op.args,
                        reason = op.reason,
                        state = AiStepState.PENDING,
                    )
                }
                val updated = task
                    .withSteps(steps)
                    .withState(if (steps.isEmpty()) AiTaskState.COMPLETED else AiTaskState.RUNNING)
                    .withSummary(result.plan.summary)
                taskStore.save(updated)
                updated
            }
            is AiPlanResult.Invalid -> {
                task.withState(AiTaskState.FAILED)
                    .withError("Plan invalide: ${result.errors.joinToString(", ")}")
                    .also { taskStore.save(it) }
            }
            is AiPlanResult.Error -> {
                task.withState(AiTaskState.FAILED)
                    .withError(result.message ?: "Erreur de planification inconnue")
                    .also { taskStore.save(it) }
            }
        }
    }

    private suspend fun executeOneStep(task: AiTask): AiTask {
        val pendingStep = task.pendingStep()
            ?: return task.withState(AiTaskState.COMPLETED).also { taskStore.save(it) }

        val stepRunning = task.copy(
            steps = task.steps.map { s ->
                if (s.id == pendingStep.id) s.copy(state = AiStepState.RUNNING) else s
            }
        )
        taskStore.save(stepRunning)

        val tx = EditorTransaction(state)
        val registry = buildReadWriteToolRegistry(state, tx)
        val tool = registry.get(pendingStep.tool)

        val result = when {
            tool == null -> {
                stepRunning.markStepFailed(pendingStep.id, "Outil inconnu: ${pendingStep.tool}")
            }
            else -> {
                val exec = withContext(Dispatchers.Default) { registry.execute(pendingStep.tool, pendingStep.args) }
                if (exec.ok) {
                    stepRunning.markStepCompleted(pendingStep.id, exec.toJson())
                } else {
                    stepRunning.markStepFailed(pendingStep.id, exec.error ?: "Échec inconnu")
                }
            }
        }

        val nextPending = result.pendingStep()
        val finalTask = if (nextPending == null) {
            result.withState(AiTaskState.COMPLETED)
        } else {
            result.withState(AiTaskState.RUNNING)
        }
        taskStore.save(finalTask)
        return finalTask
    }

    /**
     * Run the full agent loop until the task reaches a terminal state or the
     * step limit is reached.
     */
    suspend fun runUntilTerminal(task: AiTask, maxSteps: Int = 50): AiTask {
        var current = task
        var steps = 0
        while (current.state == AiTaskState.PLANNING || current.state == AiTaskState.RUNNING) {
            if (steps >= maxSteps) {
                current = current.withState(AiTaskState.FAILED).withError("Limite de étapes atteinte ($maxSteps)")
                taskStore.save(current)
                break
            }
            current = executeStep(current)
            steps++
        }
        return current
    }

    fun getTask(taskId: String): AiTask? = taskStore.load(taskId)
    fun tasksForProject(projectId: String): List<AiTask> = taskStore.tasksForProject(projectId)

    fun cancelTask(taskId: String) {
        val task = taskStore.load(taskId) ?: return
        taskStore.save(task.withState(AiTaskState.CANCELLED))
    }

    fun retryTask(taskId: String): AiTask? {
        val task = taskStore.load(taskId) ?: return null
        val resetSteps = task.steps.map { s ->
            if (s.state == AiStepState.FAILED) s.copy(state = AiStepState.PENDING, error = null, result = null) else s
        }
        val retried = task
            .withSteps(resetSteps)
            .withState(AiTaskState.PLANNING)
            .withError(null)
        taskStore.save(retried)
        return retried
    }
}

/**
 * Bridge to run the agent from the UI. Executes steps asynchronously,
 * updating the task store after each step and notifying a callback.
 */
class AiAgentBridge(
    private val runtime: AiAgentRuntime,
    private val scope: CoroutineScope,
) {
    fun startTask(
        projectId: String,
        objective: String,
        title: String? = null,
        onTaskUpdated: (AiTask) -> Unit,
    ): String {
        val task = runtime.startOrResumeTask(projectId, objective, title)
        onTaskUpdated(task)
        return task.id
    }

    fun executeNextStep(taskId: String, onTaskUpdated: (AiTask) -> Unit) {
        val task = runtime.getTask(taskId) ?: return
        scope.launch {
            val updated = runtime.executeStep(task)
            onTaskUpdated(updated)
        }
    }

    fun runFull(taskId: String, onTaskUpdated: (AiTask) -> Unit) {
        val task = runtime.getTask(taskId) ?: return
        scope.launch {
            val updated = runtime.runUntilTerminal(task)
            onTaskUpdated(updated)
        }
    }

    fun cancelTask(taskId: String) {
        runtime.cancelTask(taskId)
    }

    fun retryTask(taskId: String): AiTask? {
        return runtime.retryTask(taskId)
    }
}
