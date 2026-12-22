package app.absentmotion.ui.editor.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.absentmotion.aiagent.AiAgentService
import app.absentmotion.aiagent.AiAgentBridge
import app.absentmotion.aiagent.AiTask
import app.absentmotion.aiagent.AiTaskState
import app.absentmotion.aiagent.control.EditorTransaction
import app.absentmotion.aiagent.core.AiCancellationToken
import app.absentmotion.aiagent.core.AiConfigStore
import app.absentmotion.aiagent.core.AiProviderConfig
import app.absentmotion.aiagent.core.AiProviderException
import app.absentmotion.aiagent.core.AiProviderType
import app.absentmotion.aiagent.planner.AiPlanResult
import app.absentmotion.editor.EditorState
import app.absentmotion.ui.editor.isTablet
import app.absentmotion.ui.theme.Am
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AiTab { COMMAND, QUICK, STYLE, SETTINGS }

@Composable
fun AiPanel(state: EditorState, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember { AiAgentService(AiConfigStore(context)) }
    val tx = remember { EditorTransaction(state) }
    val taskStore = remember { app.absentmotion.aiagent.AiTaskStore(context) }
    val runtime = remember { app.absentmotion.aiagent.AiAgentRuntime(state, scope, AiConfigStore(context), taskStore) }
    val bridge = remember { app.absentmotion.aiagent.AiAgentBridge(runtime, scope) }
    var tab by remember { mutableStateOf(AiTab.COMMAND) }
    var config by remember { mutableStateOf(AiProviderConfig()) }
    var instruction by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Prêt") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var cancel by remember { mutableStateOf<AiCancellationToken?>(null) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var lastPlan by remember { mutableStateOf<AiPlanResult?>(null) }
    var lastError by remember { mutableStateOf<AiError?>(null) }
    var currentTask by remember { mutableStateOf<AiTask?>(null) }

    LaunchedEffect(Unit) {
        config = withContext(Dispatchers.IO) { service.loadConfig() }
        status = if (config.isConfigured()) "Prêt (${config.provider.label} • ${config.model})" else "Configure le provider, la clé API et le modèle."
    }

    val configuration = LocalConfiguration.current
    val panelMaxWidth = if (isTablet(configuration.smallestScreenWidthDp)) 520.dp else 420.dp
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .widthIn(min = 300.dp, max = panelMaxWidth)
            .heightIn(max = 640.dp)
            .padding(bottom = 16.dp)
            .clip(shape)
            .background(Am.Panel)
            .border(1.dp, Am.Line, shape)
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Assistant IA", color = Am.OnDark, fontSize = 17.sp)
                    Text("Commande, actions rapides, style et réglages.", color = Am.OnDarkDim, fontSize = 12.sp)
                }
                Text("Fermer", color = Am.OnDarkDim, modifier = Modifier.clickable { onClose() }.padding(8.dp), fontSize = 13.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Commande", tab == AiTab.COMMAND) { tab = AiTab.COMMAND }
                Chip("Actions", tab == AiTab.QUICK) { tab = AiTab.QUICK }
                Chip("Style", tab == AiTab.STYLE) { tab = AiTab.STYLE }
                Chip("Réglages", tab == AiTab.SETTINGS) { tab = AiTab.SETTINGS }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Am.Line))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tab) {
                    AiTab.COMMAND -> {
                        Text("Dis à l’IA ce que tu veux faire.", color = Am.OnDark, fontSize = 13.sp)
                        AiTextField(
                            value = instruction,
                            onValueChange = { instruction = it },
                            label = { Text("Ex: Coupe les silences et rends la vidéo plus dynamique", color = Am.Faint) },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ActionButton("Planifier + exécuter", enabled = !busy && instruction.isNotBlank(), accent = true) {
                                busy = true; status = "Création de la tâche..."
                                val projectId = state.projectId
                                val taskId = bridge.startTask(projectId, instruction, "Tâche IA") { t ->
                                    currentTask = t
                                    status = "Tâche prête"
                                }
                                scope.launch {
                                    bridge.runFull(taskId) { t ->
                                        currentTask = t
                                        busy = false
                                        status = when (t.state) {
                                            app.absentmotion.aiagent.AiTaskState.COMPLETED -> "Terminé"
                                            app.absentmotion.aiagent.AiTaskState.FAILED -> "Échec"
                                            app.absentmotion.aiagent.AiTaskState.CANCELLED -> "Annulé"
                                            else -> "En cours"
                                        }
                                        result = t.summary.takeIf { it.isNotBlank() } ?: ""
                                        if (t.lastError != null) {
                                            lastError = AiError("Erreur tâche", t.lastError, null)
                                        }
                                    }
                                }
                            }
                            ActionButton("Répondre", enabled = !busy && instruction.isNotBlank()) {
                                val token = AiCancellationToken(); cancel = token; busy = true; status = "Réponse en cours..."
                                scope.launch {
                                    try {
                                        val text = withContext(Dispatchers.IO) { service.ask(state, instruction, config, token) }
                                        result = text
                                        status = "Réponse reçue"
                                    } catch (e: Exception) {
                                        status = "Erreur"
                                        val code = if (e is AiProviderException) e.statusCode else null
                                        lastError = AiError(
                                            title = "Échec de la requête IA",
                                            detail = e.message,
                                            code = code,
                                        )
                                        result = e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                                    } finally { busy = false }
                                }
                            }
                        }
                        if (busy) {
                            TextButton(onClick = { cancel?.cancel(); status = "Annulé" }) { Text("Annuler", color = Am.OnDarkDim) }
                        }
                        currentTask?.let { task ->
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Am.Line))
                            Text("Tâche: ${task.title}", color = Am.OnDark, fontSize = 12.sp)
                            Text("État: ${task.state.name} • ${task.completedStepIds.size}/${task.steps.size} étapes", color = Am.OnDarkDim, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (task.state == app.absentmotion.aiagent.AiTaskState.INTERRUPTED || task.state == app.absentmotion.aiagent.AiTaskState.FAILED) {
                                    ActionButton("Reprendre", accent = true) {
                                        scope.launch {
                                            bridge.runFull(task.id) { t ->
                                                currentTask = t
                                                busy = false
                                                status = when (t.state) {
                                                    app.absentmotion.aiagent.AiTaskState.COMPLETED -> "Terminé"
                                                    app.absentmotion.aiagent.AiTaskState.FAILED -> "Échec"
                                                    else -> "En cours"
                                                }
                                            }
                                        }
                                    }
                                }
                                ActionButton("Annuler") {
                                    bridge.cancelTask(task.id)
                                    currentTask = currentTask?.copy(state = app.absentmotion.aiagent.AiTaskState.CANCELLED)
                                    status = "Annulé"
                                }
                            }
                        }
                    }

                    AiTab.QUICK -> {
                        Text("Actions rapides (réelles, sur le projet actuel).", color = Am.OnDark, fontSize = 13.sp)
                        QuickAction("Inspecter le projet") {
                            scope.launch { result = withContext(Dispatchers.Default) { service.projectContext(state).toString(2) }; status = "Projet inspecté" }
                        }
                        QuickAction("Infos clip sélectionné") {
                            scope.launch {
                                val res = withContext(Dispatchers.Default) { service.toolRegistry(state).execute("inspect_selected_clip", org.json.JSONObject()) }
                                result = res.toJson().toString(2); status = if (res.ok) "Clip inspecté" else "Aucun clip sélectionné"
                            }
                        }
                        QuickAction("Supprimer les silences (clip sélectionné)") {
                            val id = state.selectedId
                            if (id == null) { status = "Sélectionne un clip audio/vidéo d'abord"; result = "" }
                            else scope.launch {
                                busy = true; status = "Détection des silences..."
                                try {
                                    val res = withContext(Dispatchers.Default) {
                                        service.executeTool(state, tx, "remove_silence", org.json.JSONObject().put("layerId", id))
                                    }
                                    result = res.toJson().toString(2)
                                    status = if (res.ok) "Silences traités" else "Échec suppression silences"
                                } catch (e: Exception) { status = "Erreur"; result = e.message ?: e.toString() }
                                finally { busy = false }
                            }
                        }
                        QuickAction("Masquer le calque sélectionné") {
                            runTool(service, state, tx, "set_layer_visibility", """{"layerId": ${state.selectedId ?: -1}, "hidden": true}""", scope) { result = it; status = "Action terminée" }
                        }
                        QuickAction("Afficher le calque sélectionné") {
                            runTool(service, state, tx, "set_layer_visibility", """{"layerId": ${state.selectedId ?: -1}, "hidden": false}""", scope) { result = it; status = "Action terminée" }
                        }
                        QuickAction("Annuler (Undo)") {
                            scope.launch { val r = withContext(Dispatchers.Default) { service.executeTool(state, tx, "undo", org.json.JSONObject()) }; result = r.toJson().toString(2); status = "Undo" }
                        }
                        QuickAction("Rétablir (Redo)") {
                            scope.launch { val r = withContext(Dispatchers.Default) { service.executeTool(state, tx, "redo", org.json.JSONObject()) }; result = r.toJson().toString(2); status = "Redo" }
                        }
                        Text("Les actions complexes (silences, montage auto, style) utilisent l’onglet Commande.", color = Am.OnDarkDim, fontSize = 12.sp)
                    }

                    AiTab.STYLE -> {
                        Text("Style de montage (apprentissage)", color = Am.OnDark, fontSize = 14.sp)
                        Text("Le profil de style local est en cours d’intégration (Task 005). Pour l’instant, l’IA utilise le contexte du projet et tes instructions explicites.", color = Am.OnDarkDim, fontSize = 12.sp)
                        Text("Priorité : tes instructions actuelles > préférences apprises.", color = Am.OnDarkDim, fontSize = 12.sp)
                    }

                    AiTab.SETTINGS -> {
                        Text("Provider", color = Am.OnDark, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AiProviderType.entries.forEach { type ->
                                Chip(type.label, config.provider == type) {
                                    config = config.copy(provider = type, endpoint = if (config.endpoint.isBlank() || config.endpoint == config.provider.defaultEndpoint) type.defaultEndpoint else config.endpoint)
                                }
                            }
                        }
                        AiTextField(value = config.endpoint, onValueChange = { config = config.copy(endpoint = it) }, label = { Text("Endpoint API") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        AiTextField(value = config.model, onValueChange = { config = config.copy(model = it) }, label = { Text("Modèle") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        AiTextField(value = config.apiKey, onValueChange = { config = config.copy(apiKey = it) }, label = { Text("Clé API (stockée chiffrée)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton("Sauver", enabled = !busy, accent = true) {
                                scope.launch {
                                    status = "Sauvegarde..."
                                    withContext(Dispatchers.IO) { service.saveConfig(config) }
                                    config = withContext(Dispatchers.IO) { service.loadConfig() }
                                    status = if (config.isConfigured()) "Config sauvegardée" else "Config incomplète"
                                }
                            }
                            ActionButton("Charger modèles", enabled = !busy) {
                                busy = true; status = "Chargement des modèles..."
                                scope.launch {
                                    try {
                                        val found = withContext(Dispatchers.IO) { service.discoverModels(config) }
                                        models = found.map { it.id }
                                        status = if (models.isEmpty()) "Aucun modèle trouvé" else "${models.size} modèles trouvés"
                                        if (models.isNotEmpty()) result = models.take(50).joinToString("\n")
                                    } catch (e: Exception) {
                                        status = "Échec découverte modèles"
                                        result = e.message ?: e::class.java.simpleName
                                    } finally { busy = false }
                                }
                            }
                        }
                        if (models.isNotEmpty()) {
                            Text("Modèles (toucher pour sélectionner)", color = Am.OnDarkDim, fontSize = 12.sp)
                            models.take(30).forEach { m ->
                                Text(m, color = if (config.model == m) Am.Accent else Am.OnDark, modifier = Modifier.fillMaxWidth().clickable { config = config.copy(model = m) }.padding(vertical = 6.dp), fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (result.isNotBlank()) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Am.Line))
                    Text("Résultat", color = Am.OnDarkDim, fontSize = 12.sp)
                    Text(result, color = Am.OnDark, fontSize = 12.sp)
                }
                AiErrorCard(lastError, onDismiss = { lastError = null })
                Text("Statut: $status", color = if (busy) Am.Accent else Am.OnDarkDim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
) {
    val colors = OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = Am.Field,
        focusedContainerColor = Am.FieldHi,
        disabledContainerColor = Am.Field.copy(alpha = 0.4f),
        unfocusedLabelColor = Am.OnDarkDim,
        focusedLabelColor = Am.Accent,
        unfocusedTextColor = Am.OnDark,
        focusedTextColor = Am.OnDark,
        disabledTextColor = Am.Inactive,
        unfocusedPlaceholderColor = Am.Faint,
        disabledLabelColor = Am.Inactive,
        unfocusedBorderColor = Am.Line,
        focusedBorderColor = Am.Accent,
        disabledBorderColor = Am.Line.copy(alpha = 0.5f),
        cursorColor = Am.Accent,
    )
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label,
        modifier = modifier,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        enabled = enabled,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = TextStyle(color = Am.OnDark),
        colors = colors,
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) Am.Accent.copy(alpha = 0.20f) else Am.PanelInset
    val fg = if (selected) Am.Accent else Am.OnDarkDim
    Box(
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bg)
            .border(1.dp, if (selected) Am.Accent.copy(alpha = 0.45f) else Am.Line, RoundedCornerShape(10.dp))
            .clickable { onClick() }.padding(horizontal = 10.dp, vertical = 7.dp)
    ) { Text(label, color = fg, fontSize = 12.sp) }
}

@Composable
private fun ActionButton(label: String, enabled: Boolean = true, accent: Boolean = false, onClick: () -> Unit) {
    val fg = when { !enabled -> Am.OnDarkDim.copy(alpha = 0.5f); accent -> Am.Accent; else -> Am.OnDark }
    Box(
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (accent) Am.Accent.copy(alpha = 0.12f) else Am.PanelInset)
            .border(1.dp, if (accent) Am.Accent.copy(alpha = 0.35f) else Am.Line, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }.padding(horizontal = 12.dp, vertical = 9.dp)
    ) { Text(label, color = fg, fontSize = 12.sp) }
}

@Composable
private fun QuickAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Am.PanelInset)
            .border(1.dp, Am.Line, RoundedCornerShape(10.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 10.dp)
    ) { Text(label, color = Am.OnDark, fontSize = 13.sp) }
}

private fun runTool(service: AiAgentService, state: EditorState, tx: EditorTransaction, name: String, argsJson: String, scope: kotlinx.coroutines.CoroutineScope, onDone: (String) -> Unit) {
    scope.launch {
        val res = withContext(Dispatchers.Default) {
            runCatching { service.executeTool(state, tx, name, org.json.JSONObject(argsJson)) }
                .getOrElse { app.absentmotion.aiagent.tools.ToolResult(ok = false, error = it.message ?: "error") }
        }
        onDone(res.toJson().toString(2))
    }
}

private data class AiError(val title: String, val detail: String?, val code: Int?)

@Composable
private fun AiErrorCard(error: AiError?, onDismiss: () -> Unit) {
    if (error == null) return
    var expanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Am.Warning.copy(alpha = 0.10f))
            .border(1.dp, Am.Warning.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(error.title, color = Am.Warning, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Fermer", fontSize = 12.sp) }
            }
            error.detail?.let {
                Text(it, color = Am.OnDark, fontSize = 12.sp)
            }
            if (error.code != null || error.detail != null) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(if (expanded) "Masquer les détails" else "Détails techniques", color = Am.OnDarkDim, fontSize = 11.sp)
                }
                if (expanded) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Am.Line))
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        error.code?.let { code ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("HTTP :", color = Am.OnDarkDim, fontSize = 11.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(code.toString(), color = Am.OnDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        error.detail?.let { detail ->
                            Text("Détail : $detail", color = Am.OnDark, fontSize = 11.sp, maxLines = 4)
                        }
                    }
                }
            }
        }
    }
}
