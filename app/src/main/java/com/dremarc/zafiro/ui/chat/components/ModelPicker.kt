package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.domain.routing.ChatRouter
import com.dremarc.zafiro.domain.routing.ChatRoute
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Attachment
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ClaudeModel
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.modelLabel
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.Engine
import com.dremarc.zafiro.ui.common.EngineLogo
import com.dremarc.zafiro.ui.common.engineOf
import androidx.compose.foundation.shape.CircleShape

/** Lo que responderá de verdad, con las mismas reglas que el enrutado. */
internal fun engineLabel(
    settings: AppSettings,
    automatic: String,
    history: List<ChatMessage> = emptyList(),
    attachments: List<Attachment> = emptyList(),
): String = when (val route = ChatRouter.route(settings, history, attachments)) {
    ChatRoute.Claude -> modelLabel(settings.model.ifBlank { AppSettings.DEFAULT_MODEL })
    is ChatRoute.Free -> if (route.strict) route.providers.first().label else automatic
}

/** Motor que responderá, para su logo. */
private fun activeEngine(settings: AppSettings, history: List<ChatMessage>, attachments: List<Attachment>): Engine =
    when (val route = ChatRouter.route(settings, history, attachments)) {
        ChatRoute.Claude -> Engine.CLAUDE
        is ChatRoute.Free -> if (route.strict) engineOf(route.providers.first()) else Engine.AUTO
    }

/** Modelo activo, junto al campo de texto para alcanzarlo con el pulgar; al tocarlo se elige. */
@Composable
fun ModelChip(
    settings: AppSettings,
    history: List<ChatMessage>,
    attachments: List<Attachment>,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = true,
        onClick = onClick,
        label = {
            Text(
                engineLabel(settings, tr("Automático"), history, attachments),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = {
            Icon(Icons.Filled.ArrowDropDown, contentDescription = tr("Elegir modelo"), modifier = Modifier.size(18.dp))
        },
        leadingIcon = { EngineLogo(activeEngine(settings, history, attachments), size = 22.dp) },
        shape = CircleShape,
        // Tope de ancho: un nombre largo no deja sin sitio a los botones de la derecha.
        modifier = Modifier.widthIn(max = 200.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelSheet(
    settings: AppSettings,
    onSelect: (engine: String, model: String?) -> Unit,
    onOpenUsage: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        ModelList(settings, onSelect, onOpenUsage)
    }
}

@Composable
internal fun ModelList(settings: AppSettings, onSelect: (String, String?) -> Unit, onOpenUsage: () -> Unit) {
    val others = FreeProvider.values().filter { settings.freeAi[it]?.apiKey?.isNotBlank() == true }
    val pinned = others.firstOrNull { it.name == settings.engine }
    val claudeFixed = settings.engine != AppSettings.ENGINE_AUTO && pinned == null
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(
            tr("Elegir modelo"),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        Heading("Claude")
        ClaudeModel.values().forEach { model ->
            Option(
                engine = Engine.CLAUDE,
                title = model.label,
                detail = tr(model.hint),
                selected = claudeFixed && settings.model == model.id,
                onClick = { onSelect(AppSettings.ENGINE_CLAUDE, model.id) },
            )
        }
        Heading(tr("General"))
        Option(
            engine = Engine.AUTO,
            title = tr("Automático"),
            detail = tr(
                "Tus IA gratis si están activadas; si no, {0}",
                modelLabel(settings.model.ifBlank { AppSettings.DEFAULT_MODEL }),
            ),
            selected = !claudeFixed && pinned == null,
            onClick = { onSelect(AppSettings.ENGINE_AUTO, null) },
        )
        if (others.isEmpty()) {
            Text(
                tr("Para usar otras IA, añade sus claves en Ajustes."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        } else {
            Heading(tr("Otras IA"))
            Surface(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(
                    tr("Aviso: los planes gratis pueden usar lo que envías para mejorar sus modelos. No envíes datos privados ni sensibles."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
            others.forEach { provider ->
                val name = settings.freeAi[provider]?.model.orEmpty().ifBlank { provider.defaultModel }
                Option(
                    engine = engineOf(provider),
                    title = provider.label,
                    detail = "$name · ${if (provider.paid) tr("De pago") else tr("Gratis")}",
                    selected = pinned == provider,
                    onClick = { onSelect(provider.name, null) },
                )
            }
        }
        Text(
            tr(
                "Con Google, búsqueda web, extensiones o imágenes/PDF responde Claude. " +
                    "Los chats con datos de Google o de servidores MCP siguen en Claude.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        TextButton(onClick = onOpenUsage, modifier = Modifier.padding(horizontal = 12.dp)) { Text(tr("Ver uso")) }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** Opción compacta: fila de 56 dp; la elegida se marca con fondo tonal y un check. */
@Composable
private fun Option(engine: Engine, title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EngineLogo(engine, size = 40.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = tr("Elegido"), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
