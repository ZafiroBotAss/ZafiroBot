package com.dremarc.zafiro.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.WelcomeState
import com.dremarc.zafiro.domain.welcome.WelcomeTask
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Arena
import com.dremarc.zafiro.ui.theme.Spacing

/**
 * Lista de primeros pasos para una persona nueva. Desaparece sola cuando todo está hecho.
 * Borrador simple a propósito: solo texto y marcas, sin tarjeta ni adornos, para que el diseño final
 * lo ponga el chat principal. Los textos están en [WelcomeTexts]; las marcas, aquí abajo.
 */
@Composable
fun WelcomeChecklist(state: WelcomeState, modifier: Modifier = Modifier) {
    if (!state.visible) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            tr(WelcomeTexts.TITLE),
            style = MaterialTheme.typography.titleSmall,
            color = Arena.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Text(tr(WelcomeTexts.SUBTITLE), style = MaterialTheme.typography.bodySmall, color = Arena.textSecondary)
        WelcomeTask.entries.forEach { task -> WelcomeRow(task, done = task in state.done) }
    }
}

private const val MARK_DONE = "✓"
private const val MARK_TODO = "○"

@Composable
private fun WelcomeRow(task: WelcomeTask, done: Boolean) {
    val status = if (done) tr("Hecho") else tr("Pendiente")
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = status },
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(if (done) MARK_DONE else MARK_TODO, style = MaterialTheme.typography.titleMedium, color = Arena.textPrimary)
        Column(modifier = Modifier.padding(bottom = 2.dp)) {
            Text(
                tr(WelcomeTexts.title(task)),
                style = MaterialTheme.typography.bodyLarge,
                color = if (done) Arena.textSecondary else Arena.textPrimary,
                textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
            )
            Text(tr(WelcomeTexts.detail(task)), style = MaterialTheme.typography.bodySmall, color = Arena.textSecondary)
        }
    }
}
