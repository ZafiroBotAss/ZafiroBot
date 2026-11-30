package com.dremarc.zafiro.ui.usage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dremarc.zafiro.data.usage.LimitSnapshot
import com.dremarc.zafiro.data.usage.UsageLog
import com.dremarc.zafiro.data.usage.byModel
import com.dremarc.zafiro.data.usage.lastDays
import com.dremarc.zafiro.data.usage.totals
import com.dremarc.zafiro.domain.model.modelLabel
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** 950 · 1,2 k · 3,4 M, con el separador decimal del idioma. */
internal fun formatTokens(count: Long, locale: Locale = Locale(I18n.language)): String = when {
    count >= 1_000_000 -> "%.1f M".format(locale, count / 1_000_000.0)
    count >= 1_000 -> "%.1f k".format(locale, count / 1_000.0)
    else -> count.toString()
}

private fun date(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale(I18n.language)))

private fun windowName(window: String): String = when (window) {
    "five_hour" -> tr("Sesión de 5 horas")
    "seven_day" -> tr("Semana")
    else -> window.replace('_', ' ')
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(usage: UsageLog, onBack: () -> Unit) {
    val data by usage.data.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val month = lastDays(data.records, 30, now, zone)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Uso")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Volver"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section(tr("Límites de tu plan de Claude")) {
                if (data.limits.isEmpty()) {
                    Small(tr("Aparecen después de tu próximo mensaje con Claude Code."))
                }
                data.limits.forEach { Limit(it, now) }
            }

            Section(tr("Tokens en esta app")) {
                if (data.records.isEmpty()) Small(tr("Aún no hay uso. Aparecerá al chatear."))
                listOf(
                    tr("Hoy") to 1L,
                    tr("Últimos 7 días") to 7L,
                    tr("Últimos 30 días") to 30L,
                ).forEach { (label, days) ->
                    val sum = totals(lastDays(data.records, days, now, zone))
                    Line(label, formatTokens(sum.total))
                    Small(
                        tr(
                            "Respuestas: {0} · entrada {1} (de caché {2}) · salida {3}",
                            sum.replies, formatTokens(sum.input + sum.cached), formatTokens(sum.cached),
                            formatTokens(sum.output),
                        ),
                    )
                }
            }

            val models = byModel(month)
            if (models.isNotEmpty()) {
                Section(tr("Por modelo (30 días)")) {
                    val max = models.first().second.total.coerceAtLeast(1)
                    models.forEach { (model, sum) ->
                        Line(modelLabel(model), formatTokens(sum.total))
                        LinearProgressIndicator(
                            progress = { sum.total.toFloat() / max },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            val cost = totals(month).costUsd
            if (cost > 0) {
                Section(tr("Costo equivalente en API (30 días)")) {
                    Text("US$ %.4f".format(Locale(I18n.language), cost), style = MaterialTheme.typography.titleLarge)
                    Small(tr("Solo respuestas de Claude Code. Con tu suscripción no se cobra aparte."))
                }
            }

            Small(
                tr(
                    "Cuenta chat, Radar y WhatsApp de esta app. No incluye la Terminal, imágenes ni otros dispositivos. " +
                        "Una respuesta detenida o con error puede no contarse.",
                ),
            )
            if (data.records.isNotEmpty()) {
                TextButton(onClick = { confirming = true }) { Text(tr("Borrar historial de uso")) }
            }
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(tr("Borrar historial de uso")) },
            text = { Text(tr("Se borran las cifras guardadas. Tus conversaciones no cambian.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    usage.clear()
                }) { Text(tr("Eliminar")) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(tr("Cancelar")) } },
        )
    }
}

@Composable
private fun Limit(limit: LimitSnapshot, now: Long) {
    val reset = limit.resetsAt?.times(1000)
    // Pasada la hora de reinicio, la cifra guardada ya no vale.
    val expired = reset != null && reset < now
    val used = limit.utilization.takeUnless { expired }
    Line(windowName(limit.window), used?.let { tr("{0} % usado", (it * 100).roundToInt()) } ?: "—")
    if (used != null) {
        LinearProgressIndicator(progress = { used.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    }
    val status = when {
        expired -> tr("Ya se reinició; se actualiza con el próximo mensaje.")
        reset != null -> tr("Se reinicia: {0}", date(reset))
        else -> null
    }
    status?.let { Small(it) }
    Small(tr("Actualizado: {0}", date(limit.seenAt)))
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun Small(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
