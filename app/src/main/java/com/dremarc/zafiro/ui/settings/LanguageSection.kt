package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.Language
import com.dremarc.zafiro.i18n.LanguageManager
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing

@Composable
fun LanguageSection(languages: LanguageManager) {
    val state by languages.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { languages.refresh() }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MutedText(tr("El español viene incluido. Los demás se descargan al elegirlos."))
            // El idioma activo se muestra aunque no haya conexión para traer la lista.
            val current = Language(I18n.language, I18n.language)
            val options = (listOf(Language(I18n.BASE, "Español")) + state.available +
                listOf(current)).distinctBy { it.code }
            Column {
                options.forEach { language ->
                    LanguageRow(
                        name = language.name,
                        selected = I18n.language == language.code,
                        enabled = !state.busy,
                        onClick = { languages.select(language.code) },
                    )
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            OutlinedButton(onClick = languages::refresh, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Actualizar lista"))
            }
        }
    }
}

/** Fila de idioma: el idioma activo se resalta con el color del tema. */
@Composable
private fun LanguageRow(name: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val highlight = if (selected) {
        Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .then(highlight)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}
