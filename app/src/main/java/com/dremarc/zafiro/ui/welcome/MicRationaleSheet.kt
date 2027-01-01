package com.dremarc.zafiro.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dremarc.zafiro.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.domain.welcome.WelcomeTexts
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.theme.Spacing

/**
 * Pantalla 3: hoja que aparece ANTES del permiso del micrófono de Android.
 * Hoja redondeada de Material por ahora (el papel rasgado lo pone el estilo lápiz después).
 * «Entendido» sigue con la petición de permiso; «Ahora no» solo cierra la hoja (el paso queda sin marcar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicRationaleSheet(onUnderstood: () -> Unit, onLater: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onLater,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.screenMargin).padding(bottom = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            WelcomeFish(size = 56.dp)
            Text(tr(WelcomeTexts.MIC_TITLE), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text(tr(WelcomeTexts.MIC_BODY), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            Button(onClick = onUnderstood, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(tr(WelcomeTexts.MIC_OK)) }
            TextButton(onClick = onLater, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr(WelcomeTexts.MIC_LATER)) }
        }
    }
}
