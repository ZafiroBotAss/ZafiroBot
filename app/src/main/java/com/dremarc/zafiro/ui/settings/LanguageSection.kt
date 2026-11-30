package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.Language
import com.dremarc.zafiro.i18n.LanguageManager
import com.dremarc.zafiro.i18n.tr

@Composable
fun LanguageSection(languages: LanguageManager) {
    val state by languages.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { languages.refresh() }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("El español viene incluido. Los demás se descargan al elegirlos."))
        // El idioma activo se muestra aunque no haya conexión para traer la lista.
        val current = Language(I18n.language, I18n.language)
        val options = (listOf(Language(I18n.BASE, "Español")) + state.available +
            listOf(current)).distinctBy { it.code }
        options.forEach { language ->
            ListItem(
                headlineContent = { Text(language.name) },
                leadingContent = { RadioButton(selected = I18n.language == language.code, onClick = null) },
                modifier = Modifier.clickable(enabled = !state.busy) { languages.select(language.code) },
            )
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { Text(it) }
        OutlinedButton(onClick = languages::refresh, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Actualizar lista"))
        }
    }
}
