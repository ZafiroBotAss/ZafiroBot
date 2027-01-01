package com.dremarc.zafiro.ui.welcome

import androidx.compose.foundation.layout.heightIn
import com.dremarc.zafiro.ui.common.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.AnswerButton
import com.dremarc.zafiro.i18n.tr

/** Pantalla 7: el botón que va debajo de la última respuesta fija del chat. [AnswerButton.label] es clave en español. */
@Composable
fun FixedAnswerButton(button: AnswerButton, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) { Text(tr(button.label)) }
}
