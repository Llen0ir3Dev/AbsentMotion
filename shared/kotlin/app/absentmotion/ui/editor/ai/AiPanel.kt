package app.absentmotion.ui.editor.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

@Composable
fun AiPanel(state: EditorState, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember { AiAgentService(AiConfigStore(context)) }
    var config by remember { mutableStateOf(AiProviderConfig()) }
    var instruction by remember { mutableStateOf("") }
    var response by remember { mutableStateOf("") }
    var planJson by remember { mutableStateOf("") }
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
        Text("AbsentMotion AI (Foundation)", color = Am.OnDark)
        Text("Mode: Copilot planning (read-only). The AI can inspect project context and propose a validated plan. No timeline changes are executed.", color = Am.OnDark)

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
            minLines = 3,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !busy, onClick = {
                val token = AiCancellationToken()
                cancel = token
                busy = true
                status = "Contacting model..."
                scope.launch {
                    try {
                        val text = withContext(Dispatchers.IO) { service.ask(state, instruction, config, token) }
                        response = text
                        status = "Response received"
                    } catch (e: Exception) {
                        response = "Error: ${e.message ?: e::class.java.simpleName}"
                        status = "Request failed"
                    } finally {
                        busy = false
                        cancel = null
                    }
                }
            }) { Text("Ask AI", color = Am.Accent) }

            TextButton(enabled = !busy, onClick = {
                val token = AiCancellationToken()
                cancel = token
                busy = true
                status = "Generating plan..."
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) { service.plan(state, instruction, config, token) }
                        planJson = when (result) {
                            is AiPlanResult.Ready -> result.plan.toJson().toString(2)
                            is AiPlanResult.Invalid -> "INVALID PLAN:\n" + result.errors.joinToString("\n") + "\n\n" + result.plan.toJson().toString(2)
                            is AiPlanResult.Error -> "PLAN ERROR:\n${result.message}\n\n${result.rawText}"
                        }
                        status = when (result) {
                            is AiPlanResult.Ready -> "Plan generated (not executed)"
                            is AiPlanResult.Invalid -> "Plan generated but invalid"
                            is AiPlanResult.Error -> "Plan generation failed"
                        }
                    } catch (e: Exception) {
                        planJson = "Error: ${e.message ?: e::class.java.simpleName}"
                        status = "Plan generation failed"
                    } finally {
                        busy = false
                        cancel = null
                    }
                }
            }) { Text("Generate plan", color = Am.Accent) }

            if (busy) {
                TextButton(onClick = { cancel?.cancel(); status = "Cancelling..." }) { Text("Cancel", color = Am.OnDark) }
            }
        }

        Text("Status: $status", color = Am.OnDark)

        if (response.isNotBlank()) {
            Text("Response", color = Am.Accent)
            Text(response, color = Am.OnDark)
        }
        if (planJson.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("Proposed plan (not executed)", color = Am.Accent)
            Text(planJson, color = Am.OnDark)
        }

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onClose) { Text("Close", color = Am.OnDark) }
    }
}
