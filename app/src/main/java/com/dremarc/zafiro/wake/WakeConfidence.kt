package com.dremarc.zafiro.wake

import java.text.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonPrimitive

sealed interface WakeConf {
    data class Value(val conf: Float) : WakeConf
    data object Missing : WakeConf
    data object Malformed : WakeConf
}

data class ConfVerdict(val accepted: Boolean, val conf: Float?, val reason: String)

object WakeConfidence {
    const val MIN_WITH_MEDIA = 0.90f
    const val MIN_WITHOUT_MEDIA = 0.75f

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(raw: String?): WakeConf {
        if (raw.isNullOrBlank()) return WakeConf.Malformed
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return WakeConf.Malformed
        val words = obj["result"] as? JsonArray ?: return WakeConf.Missing
        var best: Float? = null
        for (item in words) {
            val entry = item as? JsonObject ?: return WakeConf.Malformed
            val word = runCatching { entry["word"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            if (word != null && plain(word) != WakeSpec.WORD) continue
            val conf = runCatching { entry["conf"]?.jsonPrimitive?.floatOrNull }.getOrNull() ?: continue
            best = if (best == null) conf else minOf(best, conf)
        }
        return best?.let { WakeConf.Value(it) } ?: WakeConf.Missing
    }

    fun minimum(media: Boolean): Float = if (media) MIN_WITH_MEDIA else MIN_WITHOUT_MEDIA

    fun verdict(conf: WakeConf, media: Boolean): ConfVerdict = when (conf) {
        WakeConf.Malformed -> ConfVerdict(false, null, "json_invalido")
        WakeConf.Missing ->
            if (media) ConfVerdict(false, null, "sin_confianza_con_medios") else ConfVerdict(true, null, "sin_confianza")
        is WakeConf.Value ->
            if (conf.conf >= minimum(media)) ConfVerdict(true, conf.conf, "confianza_ok")
            else ConfVerdict(false, conf.conf, "confianza_baja")
    }

    fun logLine(conf: Float?, media: Boolean, accepted: Boolean, reason: String): String {
        val shown = conf?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "n/a"
        return "gatillo conf=$shown medios=$media aceptado=$accepted motivo=$reason"
    }

    private fun plain(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").trim()
}
