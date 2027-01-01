package com.dremarc.zafiro.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import com.dremarc.zafiro.ui.common.pencilBox
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing

internal enum class SettingsPage(
    val title: String,
    val summary: String,
    val icon: @Composable () -> ImageVector,
    val editable: Boolean,
) {
    CONNECTIONS("Conexiones, modelo y uso", "Google Drive, Tasks, Canvas y servidores MCP", { Icons.Filled.Link }, false),
    CLAUDE("Claude Code", "Clave opcional y personalidad", { ZIcons.Claude }, true),
    MODEL("Modelo", "Modelo que usa el chat", { Icons.Filled.Memory }, true),
    FREE_AI("Otras IA", "Groq, Gemini, OpenAI, Mistral y muchas más", { ZIcons.OpenRouter }, true),
    PHONE_AI("IA en el teléfono (Qwen)", "Responde sin internet, dentro de tu teléfono", { Icons.Filled.Memory }, false),
    BACKGROUND("Segundo plano", "Batería, inicio automático y última vez que funcionó", { Icons.Filled.Notifications }, false),
    APP_CONTROL("Control de apps", "Apps que Zafiro puede tocar, con tu sí en cada paso", { ZIcons.Apps }, false),
    ABOUT("Actualizaciones", "Versión, novedades y GitHub", { Icons.Filled.SystemUpdate }, false),
    APPEARANCE("Apariencia y chat", "Búsqueda web por defecto", { ZIcons.Settings }, true),
    MESSAGES("Mensajes por voz", "Telegram: token, chat y contactos", { ZIcons.Send }, true),
    EXTENSIONS("Extensiones", "Servidores MCP y herramientas externas", { Icons.Filled.Extension }, false),
    MODS("Mods", "Paquetes de órdenes de voz y permisos", { Icons.Filled.Extension }, false),
    LANGUAGE("Idioma · Language", "Descarga y elige el idioma de la app", { Icons.Filled.Language }, false),
    BACKUP("Copia de seguridad", "Exportar y restaurar tus datos", { Icons.Filled.Backup }, false),
    AI_CONTEXT("Qué puede ver la IA", "Pendientes, calendario, notificaciones y más", { Icons.Filled.Visibility }, false),
    PENDING("Pendientes", "Recordatorios y tareas por hacer", { Icons.Filled.Notifications }, false),
    MEMORY("Memoria", "Recuerdos y carpeta de Obsidian", { Icons.Filled.Memory }, false),
    STORAGE("Almacenamiento", "Espacio usado y caché", { Icons.Filled.Storage }, false),
}

internal fun pageOf(item: SettingsItem): SettingsPage? = SettingsPage.entries.firstOrNull { it.name == item.name }

/** Filas directamente sobre la hoja, separadas con rayas a lápiz ([RowDivider]). */
@Composable
internal fun RowsCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) { content() }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider()
}

@Composable
internal fun RowIcon(icon: ImageVector) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(26.dp))
    }
}

@Composable
internal fun MenuRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit, value: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RowIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (value != null) {
                Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Hoja negra o blanca. Se guarda como antes, en «Tema oscuro». */
@Composable
internal fun ThemeRow(darkTheme: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RowIcon(Icons.Filled.DarkMode)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(tr("Hoja"), style = MaterialTheme.typography.titleMedium, color = Arena.textPrimary)
            Text(
                tr("El color del papel de toda la app. La Terminal siempre es negra."),
                style = MaterialTheme.typography.bodySmall,
                color = Arena.textSecondary,
            )
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                SheetOption(tr("Negra"), darkTheme, Modifier.weight(1f)) { onChange(true) }
                SheetOption(tr("Blanca"), !darkTheme, Modifier.weight(1f)) { onChange(false) }
            }
        }
    }
}

@Composable
private fun SheetOption(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pencilBox(if (selected) Arena.accentText else Arena.textSecondary, if (selected) Arena.accentSoft else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Arena.accentText else Arena.textPrimary)
    }
}
