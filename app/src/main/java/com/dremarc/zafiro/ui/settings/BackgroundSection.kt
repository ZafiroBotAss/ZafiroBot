package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.reminders.ReminderRuntime
import com.dremarc.zafiro.system.BackgroundFix
import com.dremarc.zafiro.system.BackgroundHealth
import com.dremarc.zafiro.system.BackgroundSystem
import com.dremarc.zafiro.system.Heartbeat
import com.dremarc.zafiro.ui.common.ShortHelp
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.ui.theme.Spacing
import com.dremarc.zafiro.wake.WakeWord

/** Qué le falta a Zafiro para seguir vivo en segundo plano y cuándo corrió de verdad por última vez. */
@Composable
internal fun BackgroundSection() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val checks = remember(refresh) { BackgroundSystem.read(context) }
    val now = remember(refresh) { System.currentTimeMillis() }
    val wakeOn = remember(refresh) { WakeWord.isEnabled(context) }
    val config = remember(refresh) { ReminderRuntime.get(context).config() }

    SectionCard(title = tr("Funcionar en segundo plano"), icon = ZIcons.Settings) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ShortHelp(
                summary = tr("Evita que el teléfono cierre a Zafiro."),
                title = tr("Funcionar en segundo plano"),
                details = listOf(tr("HyperOS y MIUI cierran apps para ahorrar batería. Si Zafiro se cierra, la palabra «Zafiro» y los avisos dejan de funcionar.")),
            )
            Text(tr("Última vez que funcionó"), style = MaterialTheme.typography.titleSmall)
            Text(
                if (wakeOn) tr("Escucha de «Zafiro»: {0}", BackgroundHealth.ago(Heartbeat.last(context, BackgroundHealth.WAKE), now))
                else tr("Escucha de «Zafiro»: apagada"),
            )
            Text(
                if (config.briefingEnabled || config.speakAloud) {
                    tr("Avisos y resumen: {0}", BackgroundHealth.ago(Heartbeat.last(context, BackgroundHealth.ALERT), now))
                } else {
                    tr("Avisos y resumen: apagados")
                },
            )
            MutedText(tr("Solo se muestra lo que Zafiro registró al ocurrir."))
        }
    }

    val pending = BackgroundHealth.pending(checks)
    if (pending.isEmpty()) {
        SectionCard { Text(tr("Todo lo que Zafiro puede comprobar está bien.")) }
    }
    pending.forEach { fix ->
        val (title, description) = texts(fix)
        SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                MutedText(description)
                OutlinedButton(
                    onClick = { BackgroundSystem.open(context, fix) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(tr("Abrir ajustes")) }
            }
        }
    }
}

private fun texts(fix: BackgroundFix): Pair<String, String> = when (fix) {
    BackgroundFix.NOTIFICATIONS -> tr("Notificaciones apagadas") to
        tr("Sin notificaciones no llegan los avisos ni el resumen.")
    BackgroundFix.BATTERY -> tr("Batería con restricciones") to
        tr("Elige «Sin restricciones» para que el sistema no cierre a Zafiro.")
    BackgroundFix.AUTOSTART -> tr("Inicio automático (Xiaomi)") to
        tr("Zafiro no puede saber si está activado. Actívalo para que vuelva a escuchar y avisar tras reiniciar.")
    BackgroundFix.EXACT_ALARMS -> tr("Alarmas exactas no permitidas") to
        tr("Sin este permiso los avisos pueden llegar con retraso.")
    BackgroundFix.ACCESSIBILITY -> tr("Accesibilidad desactivada") to
        tr("Hace falta para el control de apps. Si estaba activada, el sistema la apagó al cerrar a Zafiro.")
    BackgroundFix.ASSISTANT -> tr("Zafiro no es el asistente predeterminado") to
        tr("Opcional: para abrirlo con el gesto o el botón de encendido.")
}
