package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.KeyOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.FreeProviderSettings
import com.dremarc.zafiro.domain.model.withFreeProvider
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing

/** Ajustes de chat simple con IAs gratis. Los cambios se guardan con el botón Guardar. */
@Composable
fun FreeAiSection(
    draft: AppSettings,
    onEdit: ((AppSettings) -> AppSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        SectionCard {
            SwitchRow(
                title = tr("Usar otras IA para chat simple"),
                checked = draft.freeAiEnabled,
                onCheckedChange = { value -> onEdit { it.copy(freeAiEnabled = value) } },
            )
            MutedText(
                tr("Solo para chats sencillos. Con Google, búsqueda web o imágenes/PDF se usa Claude. Si un proveedor falla, se prueba el siguiente y, al final, Claude. Orden: Groq, Gemini, NVIDIA y OpenRouter (solo los que tengan clave). Grok es de pago: responde solo si lo eliges como modelo."),
            )
            PrivacyNotice(
                tr("Aviso: los planes gratis pueden usar lo que envías para mejorar sus modelos. No envíes datos privados ni sensibles."),
            )
            HorizontalDivider()
            SwitchRow(
                title = tr("Pasar estas claves a la Terminal"),
                checked = draft.terminalKeys,
                onCheckedChange = { value -> onEdit { it.copy(terminalKeys = value) } },
            )
            MutedText(
                tr("Los programas de la Terminal podrán leerlas. La clave de Anthropic nunca se pasa. Guarda y reinicia la terminal."),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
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
    }
}

/** Aviso de privacidad: siempre visible, con icono y el texto completo. */
@Composable
internal fun PrivacyNotice(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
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
    val hasKey = apiKey.isNotBlank()
    val status = if (hasKey) tr("Con clave") else tr("Sin clave")
    val note = when (provider) {
        FreeProvider.GROQ -> tr("Con q: no es Grok. Tiene plan gratis.")
        FreeProvider.GROK -> tr("Con k, de xAI: no es Groq. De pago: cada respuesta consume tu saldo.")
        else -> null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clickable(role = Role.Button) { open = !open }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                KeyStatusBadge(hasKey = hasKey)
                Column(modifier = Modifier.weight(1f)) {
                    Text(provider.label, style = MaterialTheme.typography.titleMedium)
                    MutedText(if (provider.paid) "$status · ${tr("De pago")}" else status)
                }
                Icon(
                    imageVector = if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (open) tr("Ocultar") else tr("Mostrar"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (open) {
                Column(
                    modifier = Modifier.padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    note?.let { MutedText(it) }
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
                    TextButton(onClick = { uriHandler.openUri(provider.keyPageUrl) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.sm))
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

/** Icono de estado: llave si hay clave guardada, llave tachada si no. La clave nunca se muestra aquí. */
@Composable
private fun KeyStatusBadge(hasKey: Boolean) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(
                color = if (hasKey) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (hasKey) Icons.Filled.Key else Icons.Filled.KeyOff,
            contentDescription = null,
            tint = if (hasKey) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
