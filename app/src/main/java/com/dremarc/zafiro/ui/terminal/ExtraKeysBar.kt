package com.dremarc.zafiro.ui.terminal

import com.dremarc.zafiro.i18n.tr
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.ui.theme.Spacing

/** Teclas que el teclado Android no ofrece en un terminal. */
@Composable
fun ExtraKeysBar(store: TerminalSessionStore, modifier: Modifier = Modifier) {
    val ctrl by store.ctrlActive.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Las más usadas primero, para que quepan sin desplazar; pegar y enlace al final.
            KeyText("ESC") { store.sendKey(KeyEvent.KEYCODE_ESCAPE) }
            KeyText("TAB") { store.sendKey(KeyEvent.KEYCODE_TAB) }
            KeyText("CTRL", active = ctrl) { store.toggleCtrl() }
            KeyIcon(Icons.Filled.KeyboardArrowLeft, tr("Izquierda")) { store.sendKey(KeyEvent.KEYCODE_DPAD_LEFT) }
            KeyIcon(Icons.Filled.KeyboardArrowUp, tr("Arriba")) { store.sendKey(KeyEvent.KEYCODE_DPAD_UP) }
            KeyIcon(Icons.Filled.KeyboardArrowDown, tr("Abajo")) { store.sendKey(KeyEvent.KEYCODE_DPAD_DOWN) }
            KeyIcon(Icons.Filled.KeyboardArrowRight, tr("Derecha")) { store.sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
            KeyText("/") { store.sendChar('/') }
            KeyText("-") { store.sendChar('-') }
            KeyText(tr("PEGAR")) { store.paste() }
            KeyText(tr("ABRIR ENLACE")) { store.openLink() }
        }
    }
}

/** Tecla con texto. Altura mínima de 48 dp para que sea cómoda de pulsar. */
@Composable
private fun KeyText(label: String, active: Boolean = false, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        colors = if (active) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            ButtonDefaults.filledTonalButtonColors()
        },
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = 0.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        // Nunca se corta ("CTR…"): una sola línea y el botón crece con el texto.
        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun KeyIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = 0.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Icon(icon, contentDescription = description)
    }
}
