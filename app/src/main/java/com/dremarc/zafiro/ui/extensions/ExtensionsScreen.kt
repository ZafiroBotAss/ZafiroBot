package com.dremarc.zafiro.ui.extensions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.extensions.ExtensionsRepository
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.data.extensions.Skill
import com.dremarc.zafiro.data.extensions.isExtensionName
import com.dremarc.zafiro.data.extensions.isServerUrl
import com.dremarc.zafiro.data.extensions.parseSkillFile
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SKILL_CHARS = 60_000
private const val EXAMPLE_NAME = "deepwiki"
private const val EXAMPLE_URL = "https://mcp.deepwiki.com/mcp"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    extensions: ExtensionsRepository,
    discover: suspend (McpServer) -> Result<List<String>>,
    onBack: () -> Unit,
) {
    val data by extensions.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingSkill by remember { mutableStateOf<Skill?>(null) }
    var addingServer by remember { mutableStateOf<McpServer?>(null) }
    var probing by remember { mutableStateOf<String?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    // Servidor y motivo: el error se muestra junto a la fila que falló.
    var serverError by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Nombre y acción de lo que se va a borrar: se confirma antes.
    var deleting by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun saveSkill(skill: Skill) = extensions.update { current ->
        current.copy(skills = current.skills.filterNot { it.name == skill.name } + skill)
    }

    fun change(name: String, edit: (McpServer) -> McpServer) = extensions.update { current ->
        current.copy(servers = current.servers.map { if (it.name == name) edit(it) else it })
    }

    fun probe(server: McpServer) {
        probing = server.name
        serverError = null
        scope.launch {
            discover(server)
                .onSuccess { tools -> change(server.name) { it.copy(tools = tools, allowed = it.allowed.filter(tools::contains)) } }
                .onFailure { serverError = server.name to it.message.orEmpty() }
            probing = null
        }
    }

    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importError = null
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val buffer = CharArray(MAX_SKILL_CHARS + 1)
                        var size = 0
                        while (size < buffer.size) {
                            val read = reader.read(buffer, size, buffer.size - size)
                            if (read < 0) break
                            size += read
                        }
                        String(buffer, 0, size)
                    }
                }.getOrNull()
            }
            val skill = text?.takeIf { it.length <= MAX_SKILL_CHARS }?.let(::parseSkillFile)
            if (skill == null) {
                importError = tr("Archivo no válido: se espera un SKILL.md con name y description.")
            } else {
                // Se revisa antes de guardar.
                editingSkill = skill
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Extensiones")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Small(tr("Para usarlas, activa «Extensiones» en el chat. Usan Claude Code, así que no funcionan junto a Mi Google."))

            Section(tr("Skills")) {
                Small(tr("Instrucciones que Claude aplica cuando vienen al caso. Solo texto: no ejecutan programas."))
                data.skills.forEach { skill ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { editingSkill = skill }) {
                            Text(skill.name, style = MaterialTheme.typography.titleSmall)
                            if (skill.description.isNotBlank()) Small(skill.description)
                        }
                        Switch(
                            checked = skill.enabled,
                            onCheckedChange = { saveSkill(skill.copy(enabled = it)) },
                            modifier = Modifier.semantics { contentDescription = skill.name },
                        )
                        IconButton(onClick = {
                            deleting = skill.name to {
                                extensions.update { current -> current.copy(skills = current.skills - skill) }
                            }
                        }) { Icon(Icons.Filled.Delete, contentDescription = tr("Eliminar {0}", skill.name)) }
                    }
                }
                OutlinedButton(onClick = { editingSkill = Skill("", "", "") }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Nueva skill"))
                }
                TextButton(onClick = { importFile.launch(arrayOf("text/*", "application/octet-stream")) }) {
                    Text(tr("Importar SKILL.md"))
                }
                importError?.let { ErrorText(it) }
            }

            Section(tr("Servidores MCP")) {
                Text(
                    tr(
                        "Son servicios externos: reciben lo que Claude les envíe, incluido lo que escribes en el chat. " +
                            "Las herramientas que marques se ejecutan sin preguntarte. Marca solo las que entiendas.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                data.servers.forEach { server ->
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(server.name, style = MaterialTheme.typography.titleSmall)
                                // Lo que va tras «?» puede ser una clave: no se muestra.
                                Small(server.url.substringBefore('?') + if ('?' in server.url) "?…" else "")
                            }
                            Switch(
                                checked = server.enabled,
                                onCheckedChange = { value -> change(server.name) { it.copy(enabled = value) } },
                                modifier = Modifier.semantics { contentDescription = server.name },
                            )
                            IconButton(onClick = {
                                deleting = server.name to {
                                    extensions.update { current -> current.copy(servers = current.servers - server) }
                                }
                            }) { Icon(Icons.Filled.Delete, contentDescription = tr("Eliminar {0}", server.name)) }
                        }
                        if (probing == server.name) LinearProgressIndicator(Modifier.fillMaxWidth())
                        serverError?.takeIf { it.first == server.name }?.let { ErrorText(it.second) }
                        TextButton(onClick = { probe(server) }, enabled = probing == null) {
                            Text(if (server.tools.isEmpty()) tr("Conectar y ver herramientas") else tr("Actualizar lista"))
                        }
                        server.tools.forEach { tool ->
                            val checked = tool in server.allowed
                            fun toggle() = change(server.name) {
                                it.copy(allowed = if (checked) it.allowed - tool else it.allowed + tool)
                            }
                            Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = checked, onCheckedChange = { toggle() })
                                Text(tool, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (server.tools.isNotEmpty() && server.allowed.isEmpty()) {
                            Small(tr("Marca al menos una herramienta para usar este servidor."))
                        }
                    }
                }
                OutlinedButton(onClick = { addingServer = McpServer("", "") }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("Añadir servidor"))
                }
                if (data.servers.none { it.name == EXAMPLE_NAME }) {
                    TextButton(onClick = {
                        extensions.update { it.copy(servers = it.servers + McpServer(EXAMPLE_NAME, EXAMPLE_URL)) }
                    }) { Text(tr("Añadir ejemplo: DeepWiki (documentación pública)")) }
                }
            }
        }
    }

    editingSkill?.let { initial ->
        // Una importada cuenta como nueva aunque traiga el nombre de otra: no la puede pisar.
        val isNew = initial !in data.skills
        val names = data.skills.map { it.name }
        val taken = if (isNew) names else names - initial.name
        SkillDialog(initial, isNew, taken, onDismiss = { editingSkill = null }) { skill ->
            // Al cambiar el nombre no debe quedar la copia antigua.
            if (!isNew && initial.name != skill.name) {
                extensions.update { current -> current.copy(skills = current.skills.filterNot { it.name == initial.name }) }
            }
            saveSkill(skill)
            editingSkill = null
        }
    }
    deleting?.let { (name, delete) ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr("¿Eliminar {0}?", name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    delete()
                }) { Text(tr("Eliminar")) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("Cancelar")) } },
        )
    }
    addingServer?.let { initial ->
        ServerDialog(initial, taken = data.servers.map { it.name }, onDismiss = { addingServer = null }) { server ->
            addingServer = null
            extensions.update { it.copy(servers = it.servers + server) }
        }
    }
}

@Composable
private fun SkillDialog(
    initial: Skill,
    isNew: Boolean,
    taken: List<String>,
    onDismiss: () -> Unit,
    onSave: (Skill) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var description by remember { mutableStateOf(initial.description) }
    var body by remember { mutableStateOf(initial.body) }
    val valid = isExtensionName(name) && name !in taken && body.isNotBlank() && body.length <= MAX_SKILL_CHARS
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) tr("Nueva skill") else tr("Editar skill")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.lowercase().replace(' ', '-') },
                    label = { Text(tr("Nombre")) },
                    isError = name in taken,
                    supportingText = {
                        Text(if (name in taken) tr("Ya existe una skill con ese nombre.") else tr("Minúsculas, números y guiones."))
                    },
                    singleLine = true,
                )
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text(tr("Cuándo usarla")) })
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(tr("Instrucciones")) },
                    minLines = 4,
                    maxLines = 10,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onSave(initial.copy(name = name, description = description.trim(), body = body.trim())) },
            ) { Text(tr("Guardar")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } },
    )
}

@Composable
private fun ServerDialog(initial: McpServer, taken: List<String>, onDismiss: () -> Unit, onSave: (McpServer) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var url by remember { mutableStateOf(initial.url) }
    var token by remember { mutableStateOf(initial.token) }
    var sse by remember { mutableStateOf(initial.sse) }
    val valid = isExtensionName(name) && name !in taken && isServerUrl(url)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Servidor MCP")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.lowercase().replace(' ', '-') },
                    label = { Text(tr("Nombre")) },
                    isError = name in taken,
                    supportingText = {
                        Text(if (name in taken) tr("Ya existe un servidor con ese nombre.") else tr("Minúsculas, números y guiones."))
                    },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text("URL") },
                    placeholder = { Text("https://…/mcp") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(tr("Token (opcional)")) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = sse, onCheckedChange = { sse = it })
                    Text(tr("Compatibilidad con servidores antiguos (SSE)"))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(McpServer(name, url, token.trim(), sse)) }) {
                Text(tr("Guardar"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } },
    )
}

@Composable
private fun Small(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
