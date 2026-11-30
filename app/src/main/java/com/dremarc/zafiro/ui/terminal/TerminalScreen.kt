package com.dremarc.zafiro.ui.terminal

import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.linux.SetupState
import com.termux.view.TerminalView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

private const val TERMINAL_TEXT_SP = 13f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(store: TerminalSessionStore, onBack: () -> Unit) {
    val setup by store.setupState.collectAsStateWithLifecycle()
    var showTools by rememberSaveable { mutableStateOf(false) }
    if (showTools) AiToolsDialog(store, onDismiss = { showTools = false })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Terminal")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
                    }
                },
                actions = {
                    if (setup == SetupState.Ready) {
                        TextButton(onClick = { showTools = true }) { Text(tr("Herramientas de IA")) }
                    }
                },
            )
        },
        // La ventana no es edge-to-edge y usa adjustResize: el sistema ya reduce el contenido
        // al abrir el teclado. Sin insets extra evitamos un doble padding.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (setup == SetupState.Ready) {
                TerminalContent(store)
            } else {
                InstallContent(setup, onInstall = store::install)
            }
        }
    }
}

@Composable
private fun TerminalContent(store: TerminalSessionStore) {
    val session by store.session.collectAsStateWithLifecycle()
    val finished by store.finished.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { store.ensureSession() }

    val current = session
    Column(Modifier.fillMaxSize()) {
        if (current == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { context ->
                    TerminalView(context, null).apply {
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setTextSize((TERMINAL_TEXT_SP * context.resources.displayMetrics.scaledDensity).toInt())
                        setTerminalViewClient(TerminalInputClient(this, store))
                        store.attach(this)
                        requestFocus()
                    }
                },
                update = { view -> if (view.currentSession !== current) view.attachSession(current) },
                onRelease = { view -> store.detach(view) },
            )

            if (finished) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        tr("El shell ha terminado."),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { store.restart() }) { Text(tr("Reiniciar")) }
                }
            }

            ExtraKeysBar(store)
        }
    }
}

@Composable
private fun InstallContent(state: SetupState, onInstall: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            SetupState.NotInstalled -> {
                Text(tr("Linux no está instalado"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    tr("Se descargan Ubuntu y Claude Code en el teléfono. La descarga es grande: conéctate a Wi-Fi antes de empezar."),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onInstall) { Text(tr("Instalar Linux")) }
            }

            is SetupState.Working -> {
                Text(state.step, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                val progress = state.progress
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            is SetupState.Failed -> {
                Text(
                    tr("No se pudo instalar Linux"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                Text(state.message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onInstall) { Text(tr("Reintentar")) }
            }

            SetupState.Ready -> Unit
        }
    }
}
