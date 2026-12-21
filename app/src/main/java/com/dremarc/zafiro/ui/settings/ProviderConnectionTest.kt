package com.dremarc.zafiro.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dremarc.zafiro.data.freeai.KeyCheck
import com.dremarc.zafiro.data.freeai.ProviderConnectionTester
import com.dremarc.zafiro.domain.model.ChatProvider
import com.dremarc.zafiro.domain.model.CustomProvider
import com.dremarc.zafiro.domain.model.FreeProvider
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.ui.common.GlowButton
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.PillChip
import com.dremarc.zafiro.ui.common.SectionHeader
import com.dremarc.zafiro.ui.theme.Spacing
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val testClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
}

/** Botón "Probar conexión": GET /models con cada clave y resultado por clave; en Gemini ofrece modelos. */
@Composable
internal fun ProviderConnectionTest(
    provider: ChatProvider,
    keys: List<String>,
    onPickModel: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    // Un resultado solo vale para el proveedor (y URL) que se probó.
    var results by remember(provider) { mutableStateOf<List<KeyCheck>?>(null) }
    val active = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        GlowButton(
            text = if (running) tr("Probando…") else tr("Probar conexión"),
            onClick = {
                running = true
                scope.launch {
                    try {
                        results = ProviderConnectionTester(testClient).test(provider, active)
                    } finally {
                        running = false
                    }
                }
            },
            icon = Icons.Filled.NetworkCheck,
            enabled = active.isNotEmpty() && !running,
        )
        results?.forEach { check ->
            val label = if (check.ok) tr("Clave {0}: ✓ OK (HTTP {1})", check.index + 1, check.code)
            else tr("Clave {0}: ✗ {1}", check.index + 1, failure(check))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (check.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            if (provider is CustomProvider && check.code == 404) {
                MutedText(tr("Este servidor no ofrece la lista de modelos; prueba a enviar un mensaje."))
            }
        }
        val models = results?.firstOrNull { it.ok }?.models.orEmpty()
        if (provider == FreeProvider.GEMINI && models.isNotEmpty()) {
            SectionHeader(tr("Modelos disponibles (toca uno para usarlo):"))
            ProviderConnectionTester.suggestedGemini(models).forEach { id ->
                PillChip(label = id, selected = false, onClick = { onPickModel(id) })
            }
        }
    }
}

private fun failure(check: KeyCheck): String {
    val status = if (check.code == 0) tr("sin conexión") else "HTTP ${check.code}"
    return check.message?.let { "$status · $it" } ?: status
}
