package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.withFreeProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Ajustes de chat simple con IAs gratis. Los cambios se guardan con el botón Guardar. */
@Composable
fun FreeAiSection(
    draft: AppSettings,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
) {
    SwitchRow(
        title = tr("Usar otras IA para chat simple"),
        checked = draft.freeAiEnabled,
        onCheckedChange = { value -> onEdit { it.copy(freeAiEnabled = value) } },
    )
    Text(
        tr("Solo para chats sencillos. Con Google, búsqueda web o imágenes/PDF se usa Claude. Si un proveedor falla, se prueba el siguiente y, al final, Claude. Orden: Groq, Gemini, NVIDIA y OpenRouter (solo los que tengan clave). Grok es de pago: responde solo si lo eliges como modelo."),
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        tr("Aviso: los planes gratis pueden usar lo que envías para mejorar sus modelos. No envíes datos privados ni sensibles."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
    SwitchRow(
        title = tr("Pasar estas claves a la Terminal"),
        checked = draft.terminalKeys,
        onCheckedChange = { value -> onEdit { it.copy(terminalKeys = value) } },
    )
    Text(
        tr("Los programas de la Terminal podrán leerlas. La clave de Anthropic nunca se pasa. Guarda y reinicia la terminal."),
        style = MaterialTheme.typography.bodySmall,
    )
    FreeProvider.values().forEach { provider ->
        val stored = draft.freeAi[provider] ?: FreeProviderSettings()
        FreeProviderFields(
            provider = provider,
            apiKey = stored.apiKey,
            model = stored.model,
            onKeyChange = { value ->
                onEdit { it.withFreeProvider(provider) { p -> p.copy(apiKey = value) } }
            },
            onModelChange = { value ->
                onEdit { it.withFreeProvider(provider) { p -> p.copy(model = value) } }
            },
        )
    }
}

/** Tarjeta plegada por proveedor: la pantalla no es un muro de campos. */
@Composable
private fun FreeProviderFields(
    provider: FreeProvider,
    apiKey: String,
    model: String,
    onKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var showKey by remember { mutableStateOf(false) }
    var open by rememberSaveable(provider.name) { mutableStateOf(false) }
    val note = when (provider) {
        FreeProvider.GROQ -> tr("Con q: no es Grok. Tiene plan gratis.")
        FreeProvider.GROK -> tr("Con k, de xAI: no es Groq. De pago: cada respuesta consume tu saldo.")
        else -> null
    }

    Card(Modifier.fillMaxWidth()) {
        Column {
            ListItem(
                headlineContent = { Text(provider.label) },
                supportingContent = {
                    val status = if (apiKey.isBlank()) tr("Sin clave") else tr("Con clave")
                    Text(if (provider.paid) "$status · ${tr("De pago")}" else status)
                },
                trailingContent = {
                    Icon(
                        imageVector = if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (open) tr("Ocultar") else tr("Mostrar"),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { open = !open },
            )
            if (open) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = onKeyChange,
                        label = { Text(tr("Clave de {0}", provider.label)) },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showKey) tr("Ocultar") else tr("Mostrar"),
                                )
                            }
                        },
                        supportingText = { Text(tr("Opcional. Se guarda cifrada en este dispositivo.")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { uriHandler.openUri(provider.keyPageUrl) }) {
                        Text(tr("Obtener clave en {0}", provider.label))
                    }
                    OutlinedTextField(
                        value = model,
                        onValueChange = onModelChange,
                        label = { Text(tr("Modelo")) },
                        placeholder = { Text(provider.defaultModel) },
                        singleLine = true,
                        supportingText = { Text(tr("Vacío: {0}", provider.defaultModel)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
