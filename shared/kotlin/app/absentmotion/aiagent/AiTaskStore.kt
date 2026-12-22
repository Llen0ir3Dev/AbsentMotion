package app.absentmotion.aiagent

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Persistent, provider-independent task storage.
 *
 * Tasks are stored as individual JSON files keyed by task id, plus an index file
 * mapping projectId -> list of task ids. This keeps project-specific context
 * separate from global preferences and survives app restarts.
 *
 * No provider-specific conversation memory is stored here; only the editing
 * agent's own task state, plans, tool results and layer references.
 */
class AiTaskStore(private val context: Context) {
    private val tasksDir: File
    private val indexFile: File
    private val cache = ConcurrentHashMap<String, AiTask>()

    init {
        tasksDir = File(context.filesDir, "ai_tasks")
        indexFile = File(tasksDir, "_index.json")
        tasksDir.mkdirs()
    }

    private fun taskFile(taskId: String) = File(tasksDir, "$taskId.json")

    private fun loadIndex(): Map<String, List<String>> {
        return runCatching {
            val root = JSONObject(indexFile.readText())
            val projects = root.optJSONObject("projects") ?: JSONObject()
            val out = mutableMapOf<String, MutableList<String>>()
            val keys = projects.keys()
            while (keys.hasNext()) {
                val pid = keys.next()
                val arr = projects.optJSONArray(pid) ?: JSONArray()
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) list.add(arr.optString(i, ""))
                out[pid] = list
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun saveIndex(index: Map<String, List<String>>) {
        runCatching {
            val root = JSONObject().apply {
                put("projects", JSONObject().apply {
                    index.forEach { (pid, tasks) ->
                        put(pid, JSONArray(tasks))
                    }
                })
            }
            indexFile.writeText(root.toString(2))
        }
    }

    fun save(task: AiTask) {
        runCatching {
            taskFile(task.id).writeText(task.toJson().toString(2))
            cache[task.id] = task
            val index = loadIndex().toMutableMap()
            val tasks = index.getOrPut(task.projectId) { mutableListOf() }.toMutableList()
            if (task.id !in tasks) tasks.add(task.id)
            index[task.projectId] = tasks
            saveIndex(index)
        }
    }

    fun load(taskId: String): AiTask? {
        return cache[taskId] ?: runCatching {
            val file = taskFile(taskId)
            if (!file.isFile) return@runCatching null
            AiTask.fromJson(JSONObject(file.readText())).also { cache[taskId] = it }
        }.getOrNull()
    }

    fun tasksForProject(projectId: String): List<AiTask> {
        val index = loadIndex()
        return (index[projectId] ?: emptyList())
            .mapNotNull { load(it) }
            .sortedByDescending { it.updatedAtMs }
    }

    fun delete(taskId: String) {
        val task = load(taskId)
        taskFile(taskId).delete()
        cache.remove(taskId)
        if (task != null) {
            val index = loadIndex().toMutableMap()
            val tasks = index[task.projectId]?.toMutableList() ?: return
            tasks.remove(taskId)
            if (tasks.isEmpty()) index.remove(task.projectId) else index[task.projectId] = tasks
            saveIndex(index)
        }
    }

    fun clearProject(projectId: String) {
        tasksForProject(projectId).forEach { delete(it.id) }
    }
}
