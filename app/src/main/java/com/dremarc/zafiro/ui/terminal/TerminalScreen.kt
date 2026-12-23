package com.dremarc.zafiro.ui.terminal

import com.dremarc.zafiro.ui.common.ZIcons
import com.dremarc.zafiro.i18n.tr
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import com.dremarc.zafiro.ui.anim.PiscesLoader
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import com.dremarc.zafiro.ui.theme.TerminalColorScheme
import com.dremarc.zafiro.ui.theme.TerminalBar
import com.dremarc.zafiro.ui.theme.TerminalBackground
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.linux.SetupState
import com.dremarc.zafiro.ui.theme.Spacing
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

    // La Terminal siempre es oscura, aunque la app esté en tema claro: texto claro sobre negro real.
    MaterialTheme(colorScheme = TerminalColorScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
    Scaffold(
        containerColor = TerminalBackground,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = { Text(tr("Terminal")) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TerminalBar),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
                    }
                },
                actions = {
                    if (setup == SetupState.Ready) {
                        FilledTonalButton(
                            onClick = { showTools = true },
                            contentPadding = PaddingValues(horizontal = Spacing.md),
                            modifier = Modifier.padding(end = Spacing.sm),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(tr("Herramientas de IA"), modifier = Modifier.padding(start = Spacing.xs), maxLines = 1)
                        }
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
                PiscesLoader(size = 40.dp)
            }
        } else {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { context ->
                    TerminalView(context, null).apply {
                        // Sin fondo propio la vista era transparente y dejaba ver el tema claro: letras claras sobre blanco.
                        setBackgroundColor(TerminalBackground.toArgb())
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
                FinishedNotice(onRestart = { store.restart() })
            }

            ExtraKeysBar(store)
        }
    }
}

/** Aviso cuando el shell termina: texto y botón para reiniciar, justo encima de la barra de teclas. */
@Composable
private fun FinishedNotice(onRestart: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("El shell ha terminado."),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRestart, modifier = Modifier.heightIn(min = 48.dp)) { Text(tr("Reiniciar")) }
        }
    }
}

@Composable
private fun InstallContent(state: SetupState, onInstall: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (state) {
                    SetupState.NotInstalled -> {
                        InstallHeroIcon(Icons.Filled.Download)
                        Text(
                            tr("Linux no está instalado"),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            tr("Se descargan Ubuntu y Claude Code en el teléfono. La descarga es grande: conéctate a Wi-Fi antes de empezar."),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onInstall, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(tr("Instalar Linux"))
                        }
                    }

                    is SetupState.Working -> {
                        InstallHeroIcon(ZIcons.Terminal)
                        Text(state.step, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        val progress = state.progress
                        if (progress != null) {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    is SetupState.Failed -> {
                        InstallHeroIcon(Icons.Filled.ErrorOutline, failed = true)
                        Text(
                            tr("No se pudo instalar Linux"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Text(state.message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Button(onClick = onInstall, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(tr("Reintentar"))
                        }
                    }

                    SetupState.Ready -> Unit
                }
            }
        }
    }
}

/** Icono grande en círculo para las pantallas de instalación. */
@Composable
private fun InstallHeroIcon(icon: ImageVector, failed: Boolean = false) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .background(
                color = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(32.dp),
        )
    }
}
