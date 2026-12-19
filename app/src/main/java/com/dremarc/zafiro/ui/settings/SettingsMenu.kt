package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.dremarc.zafiro.ui.common.GlassCard
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.ui.common.IconBadge
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.theme.Spacing

internal enum class SettingsPage(
    val title: String,
    val summary: String,
    val icon: @Composable () -> ImageVector,
    /** Las páginas con campos muestran el botón Guardar. */
    val editable: Boolean,
) {
    CLAUDE("Claude", "Clave opcional, modelo y personalidad", { ZIcons.Claude }, true),
    FREE_AI("Integración API's", "Groq, Gemini, NVIDIA, OpenRouter y Grok (de pago)", { ZIcons.OpenRouter }, true),
    APPEARANCE("Apariencia y chat", "Tema y búsqueda web", { ZIcons.Settings }, true),
    VOICE("Asistente de voz", "Micrófono, accesibilidad, notificaciones y asistente del sistema", { ZIcons.Mic }, false),
    MESSAGES("Mensajes por voz", "Telegram: token, chat y contactos", { ZIcons.Send }, true),
    MODS("Mods", "Paquetes de órdenes de voz y permisos", { Icons.Filled.Extension }, false),
    LANGUAGE("Idioma · Language", "Descarga y elige el idioma de la app", { Icons.Filled.Language }, false),
    BACKUP("Copia de seguridad", "Exportar y restaurar tus datos", { Icons.Filled.Backup }, false),
    STORAGE("Almacenamiento", "Espacio usado y caché", { Icons.Filled.Storage }, false),
    ABOUT("Actualización y acerca de", "Versión, novedades y GitHub", { Icons.Filled.Info }, false),
}

/** Menú agrupado: las entradas van de dos en dos, en el orden de [SettingsPage]. */
@Composable
internal fun SettingsMenu(onOpen: (SettingsPage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        SettingsPage.values().toList().chunked(2).forEach { group ->
            GlassCard(contentPadding = 0.dp) {
                Column {
                    group.forEachIndexed { index, page ->
                        if (index > 0) {
                            // Empieza donde termina el icono: el separador sigue al texto.
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        MenuRow(page = page, onClick = { onOpen(page) })
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(page: SettingsPage, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        IconBadge(page.icon())
        Column(modifier = Modifier.weight(1f)) {
            Text(tr(page.title), style = MaterialTheme.typography.titleMedium)
            MutedText(tr(page.summary))
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
