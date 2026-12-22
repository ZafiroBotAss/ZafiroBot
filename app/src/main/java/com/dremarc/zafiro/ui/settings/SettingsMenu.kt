package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    VOICE("Asistente predeterminado", "Micrófono, accesibilidad y asistente del sistema", { ZIcons.Mic }, false),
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

private val MAIN_PAGES = listOf(SettingsPage.CONNECTIONS, SettingsPage.CLAUDE, SettingsPage.MODEL, SettingsPage.FREE_AI, SettingsPage.VOICE, SettingsPage.BACKGROUND, SettingsPage.APP_CONTROL, SettingsPage.MESSAGES, SettingsPage.PENDING, SettingsPage.MEMORY, SettingsPage.AI_CONTEXT)
private val UPDATE_PAGES = listOf(SettingsPage.ABOUT)
private val ADVANCED_PAGES = listOf(
    SettingsPage.APPEARANCE,
    SettingsPage.EXTENSIONS,
    SettingsPage.MODS,
    SettingsPage.LANGUAGE,
    SettingsPage.BACKUP,
    SettingsPage.STORAGE,
)

@Composable
internal fun SettingsMenu(
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.screenMargin)) {
        RowsCard {
            MAIN_PAGES.forEachIndexed { index, page ->
                if (index > 0) RowDivider()
                MenuRow(page = page, onClick = { onOpen(page) })
            }
            RowDivider()
            ThemeRow(darkTheme = darkTheme, onChange = onDarkThemeChange)
            UPDATE_PAGES.forEach { page ->
                RowDivider()
                MenuRow(page = page, onClick = { onOpen(page) })
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                tr("Avanzado"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.xs).semantics { heading() },
            )
            RowsCard {
                ADVANCED_PAGES.forEachIndexed { index, page ->
                    if (index > 0) RowDivider()
                    MenuRow(page = page, onClick = { onOpen(page) })
                }
            }
        }
    }
}

@Composable
private fun RowsCard(content: @Composable () -> Unit) {
    Surface(
        shape = Arena.cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(Arena.borderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun RowIcon(icon: ImageVector) {
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(if (light) Arena.accentSoft else MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (light) Arena.accentText else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun MenuRow(page: SettingsPage, onClick: () -> Unit) {
    val title = tr(page.title)
    val summary = tr(page.summary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RowIcon(page.icon())
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThemeRow(darkTheme: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = darkTheme, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RowIcon(Icons.Filled.DarkMode)
        Column(modifier = Modifier.weight(1f)) {
            Text(tr("Tema oscuro"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                tr("Cambia el fondo de la app."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        Switch(checked = darkTheme, onCheckedChange = null)
    }
}
