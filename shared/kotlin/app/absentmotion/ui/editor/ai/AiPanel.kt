package app.absentmotion.ui.editor.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.absentmotion.aiagent.AiAgentService
import app.absentmotion.aiagent.control.EditorTransaction
import app.absentmotion.aiagent.core.AiCancellationToken
import app.absentmotion.aiagent.core.AiConfigStore
import app.absentmotion.aiagent.core.AiProviderConfig
import app.absentmotion.aiagent.core.AiProviderType
import app.absentmotion.aiagent.planner.AiPlanResult
import app.absentmotion.editor.EditorState
import app.absentmotion.ui.theme.Am
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun AiPanel(state: EditorState, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember { AiAgentService(AiConfigStore(context)) }
    val tx = remember { EditorTransaction(state) }
    var config by remember { mutableStateOf(AiProviderConfig()) }
    var instruction by remember { mutableStateOf("") }
    var response by remember { mutableStateOf("") }
    var planJson by remember { mutableStateOf("") }
    var lastPlan by remember { mutableStateOf<AiPlanResult?>(null) }
    var toolName by remember { mutableStateOf("inspect_project_settings") }
    var toolArgs by remember { mutableStateOf("{}") }
    var toolResult by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Not configured") }
    var busy by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf<AiCancellationToken?>(null) }

    LaunchedEffect(Unit) {
        config = withContext(Dispatchers.IO) { service.loadConfig() }
        status = if (config.isConfigured()) "Ready (${config.provider.label}, ${config.model})" else "Configure a provider to start"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("AbsentMotion AI", color = Am.OnDark)
        Text("Copilot + tool execution (Milestone 2 slice). The AI can inspect context, propose a plan, and execute approved tool-mapped steps. Review before executing.", color = Am.OnDark)

        Text("Provider", color = Am.OnDark)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiProviderType.entries.forEach { type ->
                TextButton(onClick = {
                    config = config.copy(provider = type, endpoint = if (config.endpoint.isBlank() || config.endpoint == config.provider.defaultEndpoint) type.defaultEndpoint else config.endpoint)
                }) { Text(type.label, color = if (config.provider == type) Am.Accent else Am.OnDark) }
            }
        }

        OutlinedTextField(
            value = config.endpoint,
            onValueChange = { config = config.copy(endpoint = it) },
            label = { Text("API endpoint") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = config.model,
            onValueChange = { config = config.copy(model = it) },
            label = { Text("Model ID") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = config.apiKey,
            onValueChange = { config = config.copy(apiKey = it) },
            label = { Text("API key (stored encrypted on device)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                scope.launch {
                    status = "Saving config..."
                    withContext(Dispatchers.IO) { service.saveConfig(config) }
                    val loaded = withContext(Dispatchers.IO) { service.loadConfig() }
                    config = loaded
                    status = if (loaded.isConfigured()) "Saved. Ready (${loaded.provider.label}, ${loaded.model})" else "Saved, but config is incomplete"
                }
            }) { Text("Save config", color = Am.Accent) }

            TextButton(onClick = {
                scope.launch {
                    val ctx = withContext(Dispatchers.Default) { service.projectContext(state).toString(2) }
                    response = "Project context:\n$ctx"
                }
            }) { Text("Inspect project", color = Am.OnDark) }
        }

        OutlinedTextField(
            value = instruction,
            onValueChange = { instruction = it },
            label = { Text("Instruction") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !busy, onClick = {
                val token = AiCancellationToken()
                cancel = token
                busy = true
                status = "Asking model..."
                scope.launch {
                    try {
                        val text = withContext(Dispatchers.IO) { service.ask(state, instruction, config, token) }
                        response = text
                        status = "Response received"
                    } catch (e: Exception) {
                        status = "Error: ${e.message ?: e::class.java.simpleName}"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Ask", color = Am.Accent) }

            TextButton(enabled = !busy, onClick = {
                val token = AiCancellationToken()
                cancel = token
                busy = true
                status = "Planning..."
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) { service.plan(state, instruction, config, token) }
                        lastPlan = result
                        val p = when (result) {
                            is AiPlanResult.Ready -> result.plan
                            is AiPlanResult.Invalid -> result.plan
                            is AiPlanResult.Error -> null
                        }
                        planJson = p?.toJson()?.toString(2) ?: when (result) {
                            is AiPlanResult.Error -> "Plan error: ${result.message}"
                            else -> "(no plan)"
                        }
                        response = when (result) {
                            is AiPlanResult.Ready -> result.rawText
                            is AiPlanResult.Invalid -> result.rawText
                            is AiPlanResult.Error -> result.rawText
                        }
                        status = when (result) {
                            is AiPlanResult.Ready -> "Plan generated"
                            is AiPlanResult.Invalid -> "Plan invalid: ${result.errors.joinToString("; ")}"
                            is AiPlanResult.Error -> "Plan error: ${result.message}"
                        }
                    } catch (e: Exception) {
                        status = "Error: ${e.message ?: e::class.java.simpleName}"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Generate plan", color = Am.Accent) }

            TextButton(enabled = !busy && (lastPlan is AiPlanResult.Ready || lastPlan is AiPlanResult.Invalid), onClick = {
                val plan = when (val r = lastPlan) {
                    is AiPlanResult.Ready -> r.plan
                    is AiPlanResult.Invalid -> r.plan
                    else -> return@TextButton
                }
                busy = true
                status = "Executing approved plan..."
                scope.launch {
                    try {
                        val exec = withContext(Dispatchers.Default) { service.executePlan(state, tx, plan, approved = true) }
                        toolResult = "Plan execution:\n" + exec.toJson().toString(2)
                        status = if (exec.ok) "Plan executed" else "Plan execution stopped: ${exec.stoppedAt}"
                    } catch (e: Exception) {
                        status = "Error: ${e.message ?: e::class.java.simpleName}"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Execute plan", color = Am.Accent) }

            TextButton(enabled = busy, onClick = { cancel?.cancel(); status = "Cancelled" }) { Text("Cancel", color = Am.OnDark) }
        }

        Text("Manual tool execution (real editor mutation)", color = Am.OnDark)
        OutlinedTextField(value = toolName, onValueChange = { toolName = it }, label = { Text("Tool name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(value = toolArgs, onValueChange = { toolArgs = it }, label = { Text("Tool args JSON") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !busy, onClick = {
                busy = true
                status = "Running tool..."
                scope.launch {
                    try {
                        val args = withContext(Dispatchers.Default) { JSONObject(toolArgs) }
                        val res = withContext(Dispatchers.Default) { service.executeTool(state, tx, toolName.trim(), args) }
                        toolResult = res.toJson().toString(2)
                        status = if (res.ok) "Tool executed: ${toolName.trim()}" else "Tool failed: ${toolName.trim()}"
                    } catch (e: Exception) {
                        status = "Error: ${e.message ?: e::class.java.simpleName}"
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Run tool", color = Am.Accent) }
            TextButton(onClick = { scope.launch { toolResult = withContext(Dispatchers.Default) { service.readWriteRegistry(state, tx).names().joinToString("\n") } } }) { Text("List tools", color = Am.OnDark) }
        }

        if (planJson.isNotBlank()) {
            Text("Plan", color = Am.OnDark)
            Text(planJson, color = Am.OnDark)
        }
        if (toolResult.isNotBlank()) {
            Text("Tool result", color = Am.OnDark)
            Text(toolResult, color = Am.OnDark)
        }
        if (response.isNotBlank()) {
            Text("Response / context", color = Am.OnDark)
            Text(response, color = Am.OnDark)
        }
        Text("Status: $status", color = Am.OnDark)
        TextButton(onClick = onClose) { Text("Close", color = Am.OnDark) }
    }
}
