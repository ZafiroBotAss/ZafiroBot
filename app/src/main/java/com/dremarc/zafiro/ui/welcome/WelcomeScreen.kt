package com.dremarc.zafiro.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WbSunny
import com.dremarc.zafiro.ui.common.Button
import com.dremarc.zafiro.ui.common.paperSheet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing


/**
 * Pantalla 1: bienvenida a pantalla completa, solo la primera vez. «Empezar» y «Ahora no» hacen lo mismo
 * (la lista «Primeros pasos» queda en Inicio): el llamador marca la bienvenida como vista y va a Inicio.
 * Componentes simples a propósito: el estilo lápiz se pone después sin tocar la lógica.
 */
@Composable
fun WelcomeScreen(onStart: () -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val rows = listOf(
        ZIcons.Mic to WelcomeTexts.WELCOME_ROW_APPS,
        Icons.Filled.Schedule to WelcomeTexts.WELCOME_ROW_REMIND,
        Icons.Filled.WbSunny to WelcomeTexts.WELCOME_ROW_INFO,
        Icons.Filled.Lock to WelcomeTexts.WELCOME_ROW_SAFE,
    )
    Column(
        modifier = modifier.fillMaxSize().paperSheet()
            // Cubre la app entera: que ningún toque llegue a lo que hay debajo.
            .pointerInput(Unit) { }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenMargin, vertical = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically),
    ) {
        WelcomeFish(size = 128.dp)
        Text(
            tr(WelcomeTexts.WELCOME_TITLE),
            style = MaterialTheme.typography.displaySmall,
            color = Arena.textPrimary,
            textAlign = TextAlign.Center,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            tr(WelcomeTexts.WELCOME_TEXT),
            style = MaterialTheme.typography.bodyLarge,
            color = Arena.textSecondary,
            textAlign = TextAlign.Center,
        )
        Column(Modifier.fillMaxWidth().padding(vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            rows.forEach { (icon, text) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Icon(icon, contentDescription = null, tint = Arena.accentText, modifier = Modifier.size(28.dp))
                    Text(tr(text), style = MaterialTheme.typography.bodyLarge, color = Arena.textPrimary)
                }
            }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(tr(WelcomeTexts.WELCOME_START), style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(tr(WelcomeTexts.WELCOME_SKIP))
        }
    }
}
