package com.dremarc.zafiro.ui.settings

import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

internal enum class SettingsPage(
    val title: String,
    val summary: String,
    val icon: ImageVector,
    /** Las páginas con campos muestran el botón Guardar. */
    val editable: Boolean,
) {
    CLAUDE("Claude", "Clave opcional, modelo y personalidad", Icons.Filled.SmartToy, true),
    FREE_AI("IA gratis y Grok", "Groq, Gemini, NVIDIA, OpenRouter y Grok (de pago)", Icons.Filled.AutoAwesome, true),
    APPEARANCE("Apariencia y chat", "Tema y búsqueda web", Icons.Filled.Palette, true),
    LANGUAGE("Idioma · Language", "Descarga y elige el idioma de la app", Icons.Filled.Language, false),
    BACKUP("Copia de seguridad", "Exportar y restaurar tus datos", Icons.Filled.Backup, false),
    STORAGE("Almacenamiento", "Espacio usado y caché", Icons.Filled.Storage, false),
    ABOUT("Actualización y acerca de", "Versión, novedades y GitHub", Icons.Filled.Info, false),
}

@Composable
internal fun SettingsMenu(onOpen: (SettingsPage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsPage.values().forEach { page ->
            Card(onClick = { onOpen(page) }, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    headlineContent = { Text(tr(page.title)) },
                    supportingContent = { Text(tr(page.summary)) },
                    leadingContent = { Icon(page.icon, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}
