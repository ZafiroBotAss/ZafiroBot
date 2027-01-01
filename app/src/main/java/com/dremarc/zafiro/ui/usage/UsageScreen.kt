package com.dremarc.zafiro.ui.usage

import com.dremarc.zafiro.ui.common.ZIcons
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import com.dremarc.zafiro.ui.common.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.dremarc.zafiro.ui.common.MutedText
import com.dremarc.zafiro.ui.common.ScreenColumn
import com.dremarc.zafiro.ui.common.SectionCard
import com.dremarc.zafiro.ui.theme.Spacing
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

/** A partir de esta fracción el límite pasa a color de aviso, y además lleva icono. */
private const val NEAR_LIMIT = 0.8

@Composable
fun UsageScreen(usage: UsageLog, onBack: () -> Unit) {
    val data by usage.data.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val month = lastDays(data.records, 30, now, zone)

    ScreenColumn(title = tr("Uso"), onBack = onBack) {
        SectionCard(title = tr("Límites de tu plan de Claude"), icon = Icons.Filled.Speed) {
            if (data.limits.isEmpty()) {
                EmptyHint(Icons.Filled.Speed, tr("Aparecen después de tu próximo mensaje con Claude Code."))
            }
            data.limits.forEachIndexed { index, limit ->
                if (index > 0) HorizontalDivider()
                LimitRow(limit, now)
            }
        }

        SectionCard(title = tr("Tokens en esta app"), icon = Icons.Filled.DataUsage) {
            if (data.records.isEmpty()) {
                EmptyHint(Icons.Filled.DataUsage, tr("Aún no hay uso. Aparecerá al chatear."))
            }
            listOf(
                tr("Hoy") to 1L,
                tr("Últimos 7 días") to 7L,
                tr("Últimos 30 días") to 30L,
            ).forEachIndexed { index, (label, days) ->
                if (index > 0) HorizontalDivider()
                val sum = totals(lastDays(data.records, days, now, zone))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleSmall)
                        MutedText(
                            tr(
                                "Respuestas: {0} · entrada {1} (de caché {2}) · salida {3}",
                                sum.replies, formatTokens(sum.input + sum.cached), formatTokens(sum.cached),
                                formatTokens(sum.output),
                            ),
                        )
                    }
                    Text(
                        formatTokens(sum.total),
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }

        val models = byModel(month)
        if (models.isNotEmpty()) {
            SectionCard(title = tr("Por modelo (30 días)"), icon = ZIcons.Auto) {
                val max = models.first().second.total.coerceAtLeast(1)
                models.forEachIndexed { index, (model, sum) ->
                    if (index > 0) HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                modelLabel(model),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatTokens(sum.total),
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        UsageBar(sum.total.toFloat() / max, MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        val cost = totals(month).costUsd
        if (cost > 0) {
            SectionCard(title = tr("Costo equivalente en API (30 días)"), icon = Icons.Filled.Payments) {
                Text(
                    "US$ %.4f".format(Locale(I18n.language), cost),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                )
                MutedText(tr("Solo respuestas de Claude Code. Con tu suscripción no se cobra aparte."))
            }
        }

        MutedText(
            tr(
                "Cuenta chat, Radar y WhatsApp de esta app. No incluye la Terminal, imágenes ni otros dispositivos. " +
                    "Una respuesta detenida o con error puede no contarse.",
            ),
        )
        if (data.records.isNotEmpty()) {
            TextButton(
                onClick = { confirming = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(tr("Borrar historial de uso")) }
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
private fun LimitRow(limit: LimitSnapshot, now: Long) {
    val reset = limit.resetsAt?.times(1000)
    // Pasada la hora de reinicio, la cifra guardada ya no vale.
    val expired = reset != null && reset < now
    val used = limit.utilization.takeUnless { expired }
    val near = used != null && used >= NEAR_LIMIT
    val tint = if (near) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val status = when {
        expired -> tr("Ya se reinició; se actualiza con el próximo mensaje.")
        reset != null -> tr("Se reinicia: {0}", date(reset))
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(windowName(limit.window), style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                used?.let { tr("{0} % usado", (it * 100).roundToInt()) } ?: "—",
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = if (near) tint else MaterialTheme.colorScheme.onSurface,
            )
            if (near) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
        if (used != null) UsageBar(used.toFloat().coerceIn(0f, 1f), tint)
        status?.let { MutedText(it) }
        MutedText(tr("Actualizado: {0}", date(limit.seenAt)))
    }
}

/** Barra fina y redondeada. El valor ya va escrito como texto, así que la barra no se lee aparte. */
@Composable
private fun UsageBar(fraction: Float, color: Color) {
    val shown by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 600),
        label = "usageBar",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clearAndSetSemantics {},
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(shown)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
private fun EmptyHint(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        MutedText(text, Modifier.weight(1f))
    }
}
