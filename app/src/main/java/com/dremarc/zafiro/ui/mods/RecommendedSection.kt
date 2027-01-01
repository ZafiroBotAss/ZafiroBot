package com.dremarc.zafiro.ui.mods

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import com.dremarc.zafiro.ui.common.Button
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dremarc.zafiro.ui.common.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dremarc.zafiro.ZafiroApplication
import com.dremarc.zafiro.data.voice.AddonState
import com.dremarc.zafiro.data.voice.SpeechVoice
import com.dremarc.zafiro.data.voice.TtsEngine
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.mods.InstalledMod
import com.dremarc.zafiro.mods.ModRepository
import com.dremarc.zafiro.mods.RecommendedMod
import com.dremarc.zafiro.mods.RecommendedMods
import com.dremarc.zafiro.mods.installErrorMessage
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.settings.SwitchRow
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Instalación rápida de lo recomendado, sin saltarse ninguna comprobación ni confirmación. */
@Composable
internal fun RecommendedSection(mods: ModRepository, onReview: (InstalledMod) -> Unit) {
    SectionCard(title = tr("Mods recomendados"), icon = Icons.Filled.Star) {
        RecommendedMods.all.forEachIndexed { index, item ->
            key(index) {
                if (index > 0) HorizontalDivider()
                Column(Modifier.padding(vertical = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                    MutedText(item.description)
                    MutedText(tr("Tamaño: {0}", formatSize(item.size)))
                    when (item) {
                        RecommendedMod.ClaudeVoice -> VoiceAddonControls()
                        is RecommendedMod.Bundled -> BundledControls(item, mods, onReview)
                    }
                }
            }
        }
    }
}

@Composable
private fun BundledControls(item: RecommendedMod.Bundled, mods: ModRepository, onReview: (InstalledMod) -> Unit) {
    val snapshot by mods.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val installed = snapshot.mods.firstOrNull { it.manifest.id == item.id }

    when {
        installed == null -> ActionButton(tr("Instalar")) {
            error = null
            scope.launch {
                withContext(Dispatchers.IO) {
                    runCatching { context.assets.open(item.asset).use { it.readBytes() } }
                        .mapCatching { mods.install(it, item.sha256).getOrThrow() }
                }.onSuccess(onReview).onFailure { error = installErrorMessage(it) }
            }
        }
        installed.enabled -> MutedText(tr("Estado: activo"))
        else -> {
            MutedText(tr("Estado: instalado"))
            ActionButton(tr("Activar")) { onReview(installed) }
        }
    }
    error?.let { ErrorText(it) }
}

@Composable
private fun VoiceAddonControls() {
    val context = LocalContext.current
    val addon = remember { (context.applicationContext as ZafiroApplication).container.voiceAddon }
    val voice = remember { SpeechVoice(context) }
    val state by addon.state.collectAsStateWithLifecycle()
    var installed by remember { mutableStateOf(addon.installed()) }
    var active by remember { mutableStateOf(voice.engine == TtsEngine.LOCAL) }

    // Al volver del instalador o de la desinstalación se comprueba de nuevo.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            addon.refresh()
            installed = addon.installed()
        }
    }

    val current = state
    when {
        installed -> {
            MutedText(if (active) tr("Estado: activo") else tr("Estado: instalado"))
            SwitchRow(
                title = tr("Usar la voz local claude"),
                subtitle = tr("Solo en Zafiro; la voz del teléfono no cambia."),
                checked = active,
                onCheckedChange = {
                    active = it
                    voice.engine = if (it) TtsEngine.LOCAL else TtsEngine.SYSTEM
                },
            )
            SecondaryButton(tr("Desinstalar")) { addon.uninstall() }
        }
        current is AddonState.Downloading -> {
            MutedText(tr("Estado: descargando {0} %", (current.progress * 100).toInt()))
            LinearProgressIndicator(progress = { current.progress }, modifier = Modifier.fillMaxWidth())
            SecondaryButton(tr("Cancelar")) { addon.cancel() }
        }
        current == AddonState.Ready -> {
            MutedText(tr("Descargado y verificado. Confirma la instalación en Android."))
            ActionButton(tr("Instalar")) { addon.install() }
            SecondaryButton(tr("Cancelar")) { addon.cancel() }
        }
        else -> {
            MutedText(tr("Estado: no instalado"))
            MutedText(tr("Incluye espeak-ng (GPL-3.0) y no forma parte de Zafiro."))
            ActionButton(tr("Instalar")) { addon.download(onReady = addon::install) }
        }
    }
    if (current is AddonState.Failed) ErrorText(current.message)
}

@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) }
}

@Composable
private fun SecondaryButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) }
}

@Composable
private fun ErrorText(message: String) {
    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

private fun formatSize(bytes: Long): String = if (bytes >= 1_000_000) {
    String.format(Locale.getDefault(), "%.0f MB", bytes / 1_000_000.0)
} else {
    String.format(Locale.getDefault(), "%.1f kB", bytes / 1_000.0)
}
