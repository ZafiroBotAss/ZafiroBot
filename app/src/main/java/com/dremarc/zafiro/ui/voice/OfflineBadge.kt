package com.dremarc.zafiro.ui.voice

import androidx.compose.runtime.Composable
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.MutedText

/** Etiqueta pequeña que avisa de que no hay internet. Quien la use decide cuándo mostrarla. */
@Composable
fun OfflineBadge() {
    MutedText(tr("Sin internet"))
}
