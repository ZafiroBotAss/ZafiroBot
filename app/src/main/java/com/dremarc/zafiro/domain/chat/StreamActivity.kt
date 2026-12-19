package com.dremarc.zafiro.domain.chat

import com.dremarc.zafiro.domain.model.ActivityKind
import com.dremarc.zafiro.domain.model.StreamEvent
import com.dremarc.zafiro.i18n.tr

enum class ActivityPhase { THINKING, REASONING, SEARCHING, TOOL, WRITING }

data class ActivitySnapshot(
    val engine: String,
    val phase: ActivityPhase,
    val detail: String?,
    val seconds: Int,
    val tokens: Long,
    val estimated: Boolean,
)

class StreamActivity(
    private val clock: () -> Long = System::currentTimeMillis,
    private val charsPerToken: Int = CHARS_PER_TOKEN,
) {
    private val startedAt = clock()
    private var engine = ""
    private var phase = ActivityPhase.THINKING
    private var detail: String? = null
    private var chars = 0L
    private var reported = 0L

    @Synchronized
    fun onEvent(event: StreamEvent) {
        when (event) {
            is StreamEvent.Engine -> engine = event.name
            is StreamEvent.TextDelta -> {
                chars += event.text.length
                if (event.text.isNotBlank()) enter(ActivityPhase.WRITING, null)
            }
            is StreamEvent.Activity -> {
                chars += event.chars
                when (event.kind) {
                    ActivityKind.REASONING -> enter(ActivityPhase.REASONING, null)
                    ActivityKind.SEARCH -> enter(ActivityPhase.SEARCHING, null)
                    ActivityKind.TOOL -> enter(ActivityPhase.TOOL, event.detail)
                }
            }
            is StreamEvent.Usage -> reported += event.usage.output
            is StreamEvent.Sources, is StreamEvent.Limits -> Unit
        }
    }

    @Synchronized
    fun snapshot(): ActivitySnapshot {
        val estimate = chars / charsPerToken
        val useReported = reported > 0
        return ActivitySnapshot(
            engine = engine,
            phase = phase,
            detail = detail,
            seconds = ((clock() - startedAt) / MILLIS).toInt().coerceAtLeast(0),
            tokens = if (useReported) reported else estimate,
            estimated = !useReported,
        )
    }

    private fun enter(next: ActivityPhase, newDetail: String?) {
        phase = next
        detail = newDetail
    }

    private companion object {
        const val CHARS_PER_TOKEN = 4
        const val MILLIS = 1000L
    }
}

fun ActivitySnapshot.statusText(): String {
    val label = when (phase) {
        ActivityPhase.THINKING -> tr("Pensando…")
        ActivityPhase.REASONING -> tr("Razonando…")
        ActivityPhase.SEARCHING -> tr("Buscando en la web…")
        ActivityPhase.TOOL -> detail?.let { tr("Ejecutando {0}…", it) } ?: tr("Ejecutando herramienta…")
        ActivityPhase.WRITING -> tr("Escribiendo…")
    }
    val count = when {
        tokens <= 0 -> null
        estimated -> tr("~{0} tokens", tokens)
        else -> tr("{0} tokens", tokens)
    }
    return "$label " + listOfNotNull(tr("{0} s", seconds), count).joinToString(" · ")
}
