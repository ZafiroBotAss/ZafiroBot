package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dremarc.zafiro.data.voice.BargeInPrefs
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing

/** Interrumpir a Zafiro hablándole encima. Desactivado por defecto. */
@Composable
internal fun BargeInCard() {
    val context = LocalContext.current
    val prefs = remember { BargeInPrefs(context) }
    var enabled by remember { mutableStateOf(prefs.enabled) }
    SectionCard(title = tr("Interrumpir hablando"), icon = ZIcons.Stop) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MutedText(
                tr(
                    "Si hablas mientras Zafiro habla, se calla y te escucha. Usa el micrófono mientras habla, con la cancelación de eco del teléfono. " +
                        "Funciona mejor con audífonos; con el altavoz puede cortarse solo. El botón Callar del panel funciona siempre."
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(tr("Callarse cuando hablo"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        prefs.enabled = it
                        enabled = it
                    },
                )
            }
        }
    }
}
