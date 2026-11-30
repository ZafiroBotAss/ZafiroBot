package com.dremarc.zafiro.data.usage

import com.dremarc.zafiro.domain.model.PlanLimit
import com.dremarc.zafiro.domain.model.TokenUsage
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId

@Serializable
data class UsageRecord(
    /** Mensaje del chat al que pertenece; null para Radar y WhatsApp. */
    val messageId: Long? = null,
    val at: Long,
    val source: String,
    val model: String,
    val input: Long,
    val output: Long,
    val cacheRead: Long = 0,
    val cacheWrite: Long = 0,
    val costUsd: Double? = null,
) {
    val totalInput: Long get() = input + cacheRead + cacheWrite
    val total: Long get() = totalInput + output
}

@Serializable
data class LimitSnapshot(val window: String, val utilization: Double? = null, val resetsAt: Long? = null, val seenAt: Long)

@Serializable
data class UsageData(val records: List<UsageRecord> = emptyList(), val limits: List<LimitSnapshot> = emptyList())

data class UsageTotals(
    val replies: Int = 0,
    val input: Long = 0,
    val output: Long = 0,
    val cached: Long = 0,
    val costUsd: Double = 0.0,
) {
    val total: Long get() = input + output + cached
}

private const val MAX_RECORDS = 3_000

fun TokenUsage.toRecord(messageId: Long?, at: Long) =
    UsageRecord(messageId, at, source, model, input, output, cacheRead, cacheWrite, costUsd)

internal fun UsageData.add(record: UsageRecord) = copy(records = (records + record).takeLast(MAX_RECORDS))

/** Sustituye solo las ventanas que llegan; las demás se conservan. */
internal fun UsageData.withLimits(update: List<PlanLimit>, at: Long): UsageData {
    val fresh = update.map { LimitSnapshot(it.window, it.utilization, it.resetsAt, at) }
    val names = fresh.map { it.window }.toSet()
    return copy(limits = (limits.filterNot { it.window in names } + fresh).sortedBy { it.window })
}

internal fun totals(records: List<UsageRecord>): UsageTotals = records.fold(UsageTotals()) { sum, r ->
    UsageTotals(
        replies = sum.replies + 1,
        input = sum.input + r.input,
        output = sum.output + r.output,
        cached = sum.cached + r.cacheRead + r.cacheWrite,
        costUsd = sum.costUsd + (r.costUsd ?: 0.0),
    )
}

/** Registros de los últimos [days] días naturales, hoy incluido. */
internal fun lastDays(records: List<UsageRecord>, days: Long, now: Long, zone: ZoneId): List<UsageRecord> {
    val from = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(days - 1)
        .atStartOfDay(zone).toInstant().toEpochMilli()
    return records.filter { it.at >= from }
}

/** Totales por modelo, de mayor a menor consumo. */
internal fun byModel(records: List<UsageRecord>): List<Pair<String, UsageTotals>> =
    records.groupBy { it.model }.map { it.key to totals(it.value) }.sortedByDescending { it.second.total }
