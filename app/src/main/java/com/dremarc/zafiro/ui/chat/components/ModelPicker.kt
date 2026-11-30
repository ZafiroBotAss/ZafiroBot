package com.dremarc.zafiro.ui.chat.components

import com.dremarc.zafiro.domain.routing.ChatRouter
import com.dremarc.zafiro.domain.routing.ChatRoute
import com.dremarc.zafiro.domain.model.ChatMessage
import com.dremarc.zafiro.domain.model.Attachment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.ClaudeModel
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.domain.model.modelLabel
import com.dremarc.zafiro.i18n.tr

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

/** Título del chat con el modelo debajo; al tocarlo se elige. */
@Composable
fun ModelTitle(
    title: String,
    settings: AppSettings,
    history: List<ChatMessage>,
    attachments: List<Attachment>,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(onClickLabel = tr("Elegir modelo"), onClick = onClick),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                engineLabel(settings, tr("Automático"), history, attachments),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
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
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Heading("Claude")
        ClaudeModel.values().forEach { model ->
            Option(
                title = model.label,
                detail = tr(model.hint),
                selected = claudeFixed && settings.model == model.id,
                onClick = { onSelect(AppSettings.ENGINE_CLAUDE, model.id) },
            )
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Heading(tr("General"))
        Option(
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
            Text(
                tr("Aviso: los planes gratis pueden usar lo que envías para mejorar sus modelos. No envíes datos privados ni sensibles."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            others.forEach { provider ->
                val name = settings.freeAi[provider]?.model.orEmpty().ifBlank { provider.defaultModel }
                Option(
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
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    )
}

@Composable
private fun Option(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = tr("Elegido"), tint = MaterialTheme.colorScheme.primary)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
    )
}
