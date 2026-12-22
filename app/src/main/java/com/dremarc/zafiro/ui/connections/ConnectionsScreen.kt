package com.dremarc.zafiro.ui.connections

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.connections.CanvasConfig
import com.dremarc.zafiro.data.connections.ConnectionPreset
import com.dremarc.zafiro.data.connections.ConnectionsController
import com.dremarc.zafiro.data.connections.ToolSafety
import com.dremarc.zafiro.data.extensions.McpServer
import com.dremarc.zafiro.domain.routing.ActiveConnections
import com.dremarc.zafiro.domain.routing.ConnectionsUse
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Spacing

/** Altura mínima de cualquier fila o botón que se toca (pauta de accesibilidad: 48 dp). */
private val TOUCH = 56.dp

private sealed interface AddDialog {
    data class Preset(val preset: ConnectionPreset) : AddDialog
    data object Canvas : AddDialog
    data object Custom : AddDialog
}

/**
 * Pantalla "Conexiones": arriba un resumen (modelo y uso), luego las conexiones y cómo agregar más.
 * Diseño sencillo y sin animaciones: filas grandes, texto del tema (respeta el tamaño de letra del
 * sistema) y cada control con su nombre para TalkBack.
 */
@Composable
fun ConnectionsScreen(
    controller: ConnectionsController,
    currentModel: String,
    use: ConnectionsUse,
    onBack: () -> Unit,
    onOpenModel: () -> Unit,
    onOpenUsage: () -> Unit,
) {
    val data by controller.servers.collectAsStateWithLifecycle()
    val canvas by controller.canvasConfig.collectAsStateWithLifecycle()
    val ui by controller.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var adding by remember { mutableStateOf<AddDialog?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.showSnackbar(it)
            controller.consumeMessage()
        }
    }

    val openBrowser: (String) -> Unit = { url ->
        ContextCompat.getMainExecutor(context).execute {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                controller.noBrowser()
            }
        }
    }

    Scaffold(
        topBar = { TopBar(onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Spacing.screenMargin, end = Spacing.screenMargin, top = Spacing.sm, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { Heading(tr("Resumen")) }
            item {
                Card {
                    NavRow(tr("Modelo"), currentModel, onOpenModel)
                    Divider()
                    NavRow(tr("Uso"), tr("Tokens, gasto y límites"), onOpenUsage)
                    Divider()
                    InfoRow(tr("Conexiones activas"), activeSummary(data.servers, canvas))
                    val active = ActiveConnections(data.servers.any { it.signedInForApi }, canvas.ready)
                    if (active.servers || active.canvas) {
                        Divider()
                        InfoRow(tr("En el chat"), use.warning(active) ?: tr("Claude las usa cuando hacen falta."))
                    }
                }
            }

            item { Heading(tr("Tus conexiones")) }
            if (data.servers.isEmpty() && canvas.baseUrl.isBlank()) {
                item { Muted(tr("Todavía no hay conexiones. Agrega una abajo.")) }
            }
            items(data.servers, key = { it.name }) { server ->
                ServerCard(
                    server = server,
                    busy = server.name in ui.busy,
                    signingIn = ui.signingIn == server.name,
                    descriptions = ui.descriptions[server.name].orEmpty(),
                    hints = ui.readOnlyHints[server.name].orEmpty(),
                    onEnabled = { controller.setEnabled(server.name, it) },
                    onTool = { tool, on -> controller.setToolAllowed(server.name, tool, on) },
                    onReadOnly = { controller.allowReadOnly(server.name) },
                    onRefresh = { controller.refreshTools(server.name) },
                    onSignIn = { controller.signIn(server.name, openBrowser) },
                    onCancelSignIn = controller::cancelSignIn,
                    onSignOut = { controller.signOut(server.name) },
                    onRemove = { removing = server.name },
                )
            }
            if (canvas.baseUrl.isNotBlank()) {
                item {
                    CanvasCard(
                        config = canvas,
                        busy = ui.canvasBusy,
                        onEnabled = { controller.saveCanvas(canvas.baseUrl, canvas.token, it) },
                        onTest = controller::testCanvas,
                        onEdit = { adding = AddDialog.Canvas },
                        onRemove = controller::removeCanvas,
                    )
                }
            }

            item { Heading(tr("Agregar")) }
            item {
                Card {
                    ConnectionPreset.values().forEachIndexed { index, preset ->
                        if (index > 0) Divider()
                        NavRow(preset.title, tr(preset.help)) { adding = AddDialog.Preset(preset) }
                    }
                    Divider()
                    NavRow(tr("Canvas (aula virtual)"), tr("Tus entregas y cursos, solo lectura")) { adding = AddDialog.Canvas }
                    Divider()
                    NavRow(tr("Otro servidor MCP"), tr("Por dirección https://")) { adding = AddDialog.Custom }
                }
            }
            item {
                Muted(
                    tr(
                        "Claude usa estas conexiones en el chat cuando tienes tu clave de Anthropic. " +
                            "Las herramientas que cambian cosas se ejecutan sin pedirte confirmación en el teléfono: " +
                            "déjalas apagadas salvo que confíes en el servidor.",
                    ),
                )
            }
        }
    }

    when (val dialog = adding) {
        is AddDialog.Preset -> PresetDialog(
            preset = dialog.preset,
            onDismiss = { adding = null },
            onAdd = { id, secret -> controller.addPreset(dialog.preset, id, secret).also { if (it == null) adding = null } },
        )
        AddDialog.Canvas -> CanvasDialog(
            config = canvas,
            onDismiss = { adding = null },
            onSave = { url, token ->
                controller.saveCanvas(url, token, enabled = true)
                controller.testCanvas()
                adding = null
            },
        )
        AddDialog.Custom -> CustomDialog(
            onDismiss = { adding = null },
            onAdd = { name, url, token, id, secret -> controller.addCustom(name, url, token, id, secret).also { if (it == null) adding = null } },
        )
        null -> Unit
    }

    removing?.let { name ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(tr("¿Quitar {0}?", name)) },
            text = { Text(tr("Se borran su token y sus herramientas elegidas de este teléfono.")) },
            confirmButton = {
                TextButton(onClick = { controller.remove(name); removing = null }) { Text(tr("Quitar")) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(tr("Cancelar")) } },
        )
    }
}

private fun activeSummary(servers: List<McpServer>, canvas: CanvasConfig): String {
    val names = servers.filter { it.signedInForApi }.map { it.name } +
        listOfNotNull("canvas".takeIf { canvas.ready })
    return if (names.isEmpty()) tr("Ninguna") else names.joinToString(", ")
}

/** Estado en palabras: lo lee TalkBack y se ve debajo del nombre. */
private fun status(server: McpServer): String = when {
    !server.enabled -> tr("Apagada")
    server.sse || !server.url.trim().startsWith("https://") -> tr("Solo para Claude Code (no es HTTPS moderno)")
    server.oauth != null && server.token.isBlank() -> tr("Falta iniciar sesión")
    server.tools.isEmpty() -> tr("Sin herramientas todavía: toca Actualizar")
    server.allowed.isEmpty() -> tr("Elige qué herramientas puede usar Claude")
    else -> tr("Lista · {0} de {1} herramientas", server.allowed.size, server.tools.size)
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
        }
        Text(
            tr("Conexiones"),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.xs).semantics { heading() },
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.sm, start = Spacing.xs).semantics { heading() },
    )
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun NavRow(title: String, summary: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TOUCH)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = TOUCH).padding(horizontal = Spacing.lg, vertical = Spacing.md)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TOUCH)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (!summary.isNullOrBlank()) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Actions(content: @Composable () -> Unit) {
    // Botones apilados a lo ancho: fáciles de tocar y no se cortan con letra grande.
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) { content() }
}

@Composable
private fun WideButton(text: String, enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = TOUCH - 8.dp)
    if (primary) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) { Text(text) }
    }
}

@Composable
private fun ServerCard(
    server: McpServer,
    busy: Boolean,
    signingIn: Boolean,
    descriptions: Map<String, String>,
    hints: Map<String, Boolean>,
    onEnabled: (Boolean) -> Unit,
    onTool: (String, Boolean) -> Unit,
    onReadOnly: () -> Unit,
    onRefresh: () -> Unit,
    onSignIn: () -> Unit,
    onCancelSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onRemove: () -> Unit,
) {
    var open by rememberSaveable(server.name) { mutableStateOf(false) }
    val state = when {
        signingIn -> tr("Esperando a que inicies sesión en el navegador")
        busy -> tr("Trabajando…")
        else -> status(server)
    }
    Card {
        SwitchRow(server.name, state, server.enabled, onEnabled)
        Divider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TOUCH)
                .clickable(role = Role.Button, onClick = { open = !open })
                .padding(horizontal = Spacing.lg)
                .semantics { stateDescription = if (open) tr("abierto") else tr("cerrado") },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (open) tr("Ocultar detalles") else tr("Ver detalles y herramientas"), style = MaterialTheme.typography.bodyLarge)
        }
        if (open) {
            Divider()
            Text(
                server.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
            Actions {
                val signedIn = server.token.isNotBlank()
                if (signingIn) {
                    WideButton(tr("Cancelar inicio de sesión"), onClick = onCancelSignIn)
                } else if (server.oauth != null) {
                    if (signedIn) {
                        WideButton(tr("Cerrar sesión"), enabled = !busy, onClick = onSignOut)
                    } else {
                        WideButton(tr("Iniciar sesión"), enabled = !busy, primary = true, onClick = onSignIn)
                    }
                }
                WideButton(tr("Actualizar herramientas"), enabled = !busy, onClick = onRefresh)
                if (server.tools.isNotEmpty()) {
                    WideButton(tr("Activar solo las de lectura"), enabled = !busy, onClick = onReadOnly)
                }
                WideButton(tr("Quitar conexión"), enabled = !busy, onClick = onRemove)
            }
            if (server.tools.isNotEmpty()) {
                Divider()
                Text(
                    tr("Herramientas que puede usar Claude"),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm).semantics { heading() },
                )
                server.tools.forEach { tool ->
                    val warning = if (ToolSafety.looksLikeWrite(tool, hints[tool])) tr("Cambia cosas: se ejecuta sin pedirte confirmación.") else null
                    val summary = listOfNotNull(descriptions[tool]?.takeIf { it.isNotBlank() }?.take(140), warning).joinToString("\n")
                    SwitchRow(tool, summary, tool in server.allowed) { onTool(tool, it) }
                }
            }
        }
    }
}

@Composable
private fun CanvasCard(
    config: CanvasConfig,
    busy: Boolean,
    onEnabled: (Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val state = when {
        busy -> tr("Probando…")
        !config.enabled -> tr("Apagada")
        config.userName.isNotBlank() -> tr("Conectado como {0} · solo lectura", config.userName)
        else -> tr("Sin probar: toca Probar conexión")
    }
    Card {
        SwitchRow(tr("Canvas"), state, config.enabled, onEnabled)
        Divider()
        Text(
            config.baseUrl,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )
        Actions {
            WideButton(tr("Probar conexión"), enabled = !busy, primary = true, onClick = onTest)
            WideButton(tr("Cambiar dirección o token"), enabled = !busy, onClick = onEdit)
            WideButton(tr("Quitar conexión"), enabled = !busy, onClick = onRemove)
        }
        Text(
            tr("Cuando preguntes por tareas, cursos o entregas, Zafiro le pasa a Claude tus próximas entregas."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
        )
    }
}

@Composable
private fun SecretField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PlainField(value: String, label: String, placeholder: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = if (placeholder != null) { { Text(placeholder) } } else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FormDialog(
    title: String,
    confirm: String,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                content()
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancelar")) } },
    )
}

@Composable
private fun PresetDialog(preset: ConnectionPreset, onDismiss: () -> Unit, onAdd: (String, String) -> String?) {
    var id by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(preset.title, tr("Agregar"), error, onDismiss, onConfirm = { error = onAdd(id, secret) }) {
        Text(
            tr(
                "Google pide un cliente propio: en Google Cloud crea un cliente OAuth de tipo \"App de escritorio\" " +
                    "y activa el servicio MCP de {0}. Pega aquí su Client ID y su secreto. Se guardan cifrados.",
                preset.title,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        PlainField(id, tr("Client ID")) { id = it }
        SecretField(secret, tr("Client secret")) { secret = it }
    }
}

@Composable
private fun CanvasDialog(config: CanvasConfig, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var url by remember { mutableStateOf(config.baseUrl) }
    var token by remember { mutableStateOf(config.token) }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        tr("Canvas"),
        tr("Guardar y probar"),
        error,
        onDismiss,
        onConfirm = {
            error = when {
                com.dremarc.zafiro.data.connections.Canvas.normalizeUrl(url) == null -> tr("La dirección debe empezar por https://")
                token.isBlank() -> tr("Pega tu token de Canvas.")
                else -> null
            }
            if (error == null) onSave(url, token)
        },
    ) {
        Text(
            tr(
                "Escribe la dirección de tu aula virtual (la que ves en el navegador al entrar). " +
                    "El token se crea en Canvas: Cuenta > Configuración > Nuevo token de acceso.",
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        PlainField(url, tr("Dirección de Canvas"), "https://…") { url = it }
        SecretField(token, tr("Token de acceso")) { token = it }
    }
}

@Composable
private fun CustomDialog(onDismiss: () -> Unit, onAdd: (String, String, String, String, String) -> String?) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var clientId by remember { mutableStateOf("") }
    var clientSecret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    FormDialog(
        tr("Otro servidor MCP"),
        tr("Agregar"),
        error,
        onDismiss,
        onConfirm = { error = onAdd(name, url, token, clientId, clientSecret) },
    ) {
        PlainField(name, tr("Nombre (corto)")) { name = it }
        PlainField(url, tr("Dirección"), "https://…/mcp") { url = it }
        SecretField(token, tr("Token (opcional; si pide sesión, usa Iniciar sesión)")) { token = it }
        PlainField(clientId, tr("Client ID (solo si el servidor lo pide)")) { clientId = it }
        SecretField(clientSecret, tr("Client secret (opcional)")) { clientSecret = it }
    }
}
