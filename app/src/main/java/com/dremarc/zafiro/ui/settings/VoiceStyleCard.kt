package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.voice.VoiceStyle
import com.dremarc.zafiro.voice.VoiceStyleStore

/** Ajustes → Estilo de voz: cómo redacta Zafiro lo que dice. No cambia la voz ni las confirmaciones. */
@Composable
internal fun VoiceStyleCard() {
    val context = LocalContext.current
    val store = remember { VoiceStyleStore(context) }
    var style by remember { mutableStateOf(store.style) }
    SectionCard(title = tr("Estilo de voz")) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            MutedText(tr("Cambia cómo te habla Zafiro, no la voz. Si tu nombre está en la memoria, a veces te llama por él."))
            VoiceStyle.entries.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = style == option, role = Role.RadioButton, onClick = {
                            style = option
                            store.style = option
                        }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    RadioButton(selected = style == option, onClick = null)
                    Column(Modifier.weight(1f)) {
                        Text(title(option), style = MaterialTheme.typography.bodyLarge)
                        Text(example(option), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun title(style: VoiceStyle): String = when (style) {
    VoiceStyle.FRIENDLY -> tr("Amigable")
    VoiceStyle.NEUTRAL -> tr("Neutral")
    VoiceStyle.BRIEF -> tr("Breve")
}

private fun example(style: VoiceStyle): String = when (style) {
    VoiceStyle.FRIENDLY -> tr("Cálido y cercano: «Listo.» al hacer algo, una o dos frases al conversar.")
    VoiceStyle.NEUTRAL -> tr("Correcto y sin adornos: «Abrí YouTube.»")
    VoiceStyle.BRIEF -> tr("Lo justo, una frase corta.")
}
