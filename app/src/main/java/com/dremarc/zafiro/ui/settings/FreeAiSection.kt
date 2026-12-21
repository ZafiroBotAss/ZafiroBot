package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.ui.common.EngineLogo
import com.dremarc.zafiro.ui.common.engineOf
import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import com.dremarc.zafiro.ui.common.GlassCard
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.neonGlow
import com.dremarc.zafiro.ui.common.pressScale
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
                tr("Solo para chats sencillos. Con Google, búsqueda web o imágenes/PDF se usa Claude. Si un proveedor falla, se prueba el siguiente y, al final, Claude. Orden: Groq, Gemini, NVIDIA y OpenRouter (solo los que tengan clave), después Local, tu llama-server, y las IA añadidas en las que lo actives. Grok, OpenAI, Mistral, DeepSeek y Cerebras son de pago: responden solo si los eliges como modelo."),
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
                    apiKeys = stored.apiKeys,
                    model = stored.model,
                    onKeysChange = { value ->
                        onEdit { it.withFreeProvider(provider) { p -> p.copy(apiKeys = value) } }
                    },
                    onModelChange = { value ->
                        onEdit { it.withFreeProvider(provider) { p -> p.copy(model = value) } }
                    },
                )
            }
        }

        CustomProvidersSection(draft = draft, onEdit = onEdit)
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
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
    apiKeys: List<String>,
    model: String,
    onKeysChange: (List<String>) -> Unit,
    onModelChange: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var showKey by remember { mutableStateOf(false) }
    var open by rememberSaveable(provider.name) { mutableStateOf(false) }
    val headerSource = remember { MutableInteractionSource() }
    val fields = apiKeys.ifEmpty { listOf("") }
    val keyCount = apiKeys.count { it.isNotBlank() }
    val status = when {
        keyCount > 1 -> tr("{0} claves", keyCount)
        keyCount == 1 -> tr("Con clave")
        else -> tr("Sin clave")
    }
    val note = when (provider) {
        FreeProvider.GROQ -> tr("Con q: no es Grok. Tiene plan gratis.")
        FreeProvider.GROK -> tr("Con k, de xAI: no es Groq. De pago: cada respuesta consume tu saldo.")
        FreeProvider.OPENAI, FreeProvider.DEEPSEEK -> tr("De pago: cada respuesta consume tu saldo.")
        FreeProvider.MISTRAL -> tr("De pago: el modo gratis de Mistral no incluye la API.")
        FreeProvider.CEREBRAS -> tr("De pago: solo tiene un crédito de prueba temporal.")
        FreeProvider.LOCAL -> tr("En este teléfono (llama-server en 127.0.0.1:8080). Escribe su --api-key. Sin clave, esta IA no se usa.")
        else -> null
    }

    GlassCard(contentPadding = 0.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .pressScale(headerSource, 0.98f)
                    .clickable(interactionSource = headerSource, indication = null, role = Role.Button) { open = !open }
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                EngineLogo(engineOf(provider), size = 44.dp, modifier = if (keyCount > 0) Modifier.neonGlow() else Modifier)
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
                    fields.forEachIndexed { index, key ->
                        val supporting: (@Composable () -> Unit)? =
                            if (index == 0 && provider != FreeProvider.LOCAL) ({ Text(tr("Opcional. Se guarda cifrada en este dispositivo.")) }) else null
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            OutlinedTextField(
                                value = key,
                                onValueChange = { value ->
                                    onKeysChange(fields.toMutableList().also { it[index] = value })
                                },
                                label = {
                                    Text(
                                        if (fields.size > 1) tr("Clave {0} de {1}", index + 1, provider.label)
                                        else tr("Clave de {0}", provider.label),
                                    )
                                },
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
                                supportingText = supporting,
                                modifier = Modifier.weight(1f),
                            )
                            if (fields.size > 1 || key.isNotBlank()) {
                                IconButton(
                                    onClick = { onKeysChange(fields.toMutableList().also { it.removeAt(index) }) },
                                    modifier = Modifier.padding(top = Spacing.sm).size(48.dp),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = tr("Quitar clave"))
                                }
                            }
                        }
                    }
                    TextButton(onClick = { onKeysChange(fields + "") }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.sm))
                        Text(tr("Añadir otra clave"))
                    }
                    // Sin página de clave (Local): no hay enlace.
                    provider.keyPageUrl?.let { url ->
                        TextButton(onClick = { uriHandler.openUri(url) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(Spacing.sm))
                            Text(tr("Obtener clave en {0}", provider.label))
                        }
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
                    ProviderConnectionTest(provider, apiKeys, onModelChange)
                }
            }
        }
    }
}
