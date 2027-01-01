package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import com.dremarc.zafiro.ui.common.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.settings.BridgeTokenStore
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

/** Conexión con Claude Code del portátil: interruptor y clave que debe llevar cada enlace zafiro://. */
@Composable
internal fun BridgeSection() {
    val store = BridgeTokenStore.get(LocalContext.current)
    val clipboard = LocalClipboardManager.current
    var enabled by remember { mutableStateOf(store.enabled) }
    var token by remember { mutableStateOf(if (store.enabled) store.token() else "") }
    var copied by remember { mutableStateOf(false) }

    SectionCard(title = tr("Conexión con Claude Code"), icon = ZIcons.Wave) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MutedText(
                tr(
                    "Permite que Claude Code, en tu portátil y por adb, le pida acciones a Zafiro (música, alarmas, abrir apps, llamadas y mensajes). " +
                        "Cada petición necesita la clave de abajo y las llamadas y los mensajes siempre te piden confirmación aquí. Desactivado por defecto."
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(tr("Activar la conexión"), style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        store.enabled = it
                        enabled = it
                        token = if (it) store.token() else ""
                        copied = false
                    },
                )
            }
            if (enabled) {
                MutedText(tr("Clave (ZAFIRO_TOKEN)"))
                Text(token, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(token))
                        copied = true
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(if (copied) tr("Copiada") else tr("Copiar clave")) }
                OutlinedButton(
                    onClick = {
                        token = store.regenerate()
                        copied = false
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(tr("Generar clave nueva")) }
            }
        }
    }
}
