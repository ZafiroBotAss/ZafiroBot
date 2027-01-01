package com.dremarc.zafiro.ui.home

import androidx.compose.runtime.Immutable
import com.dremarc.zafiro.reminders.PendingTask
import java.time.Instant
import java.time.ZoneId

/**
 * Bloques de Inicio. GUIDE (lista «Primeros pasos») y FINISHED (tarjeta «¡Ya sabes usarme!») no salen a la vez
 * que IDEAS y MORE cuando la lista está abierta: ver [homeBlocks].
 */
internal enum class HomeBlock { TALK, GUIDE, FINISHED, TODAY, IDEAS, MORE }

/**
 * Qué bloques se dibujan y en qué orden.
 *  - Lista abierta: hablar, lista y Hoy. La lista ocupa el lugar de «Ideas rápidas» y «Más cosas».
 *  - Tarjeta de terminado: va tras hablar, y el resto de Inicio sigue normal.
 *  - Sin IA lista las «Ideas rápidas» se ocultan (mandan su texto a la IA).
 */
internal fun homeBlocks(guideVisible: Boolean, finishedPending: Boolean, aiReady: Boolean): List<HomeBlock> = buildList {
    add(HomeBlock.TALK)
    if (guideVisible) {
        add(HomeBlock.GUIDE)
        add(HomeBlock.TODAY)
        return@buildList
    }
    if (finishedPending) add(HomeBlock.FINISHED)
    add(HomeBlock.TODAY)
    if (aiReady) add(HomeBlock.IDEAS)
    add(HomeBlock.MORE)
}

/** Inicio normal (sin guía): hablar, hoy, ideas y más cosas. */
internal val HomePrimaryBlocks: List<HomeBlock> = homeBlocks(guideVisible = false, finishedPending = false, aiReady = true)

internal const val MAX_HOME_PRIMARY = 5

/** Solo lo que no está en la barra inferior (Radar y Terminal ya tienen pestaña). */
internal enum class HomeTool { WHATSAPP, USAGE }

internal const val QUICK_IDEAS = 2

internal fun quickIdeas(all: List<String>): List<String> = all.take(QUICK_IDEAS)

internal fun moreIdeas(all: List<String>): List<String> = all.drop(QUICK_IDEAS)

/** [alerts] y [firstAlert] vienen de los pendientes que Radar encontró en Google. */
@Immutable
data class TodaySummary(
    val count: Int,
    val next: String?,
    val undated: Int,
    val alerts: Int = 0,
    val firstAlert: String? = null,
) {
    val isEmpty: Boolean get() = count == 0 && undated == 0 && alerts == 0
}

internal fun todaySummary(
    tasks: List<PendingTask>,
    now: Long,
    zone: ZoneId,
    radarAlerts: List<String> = emptyList(),
): TodaySummary {
    val open = tasks.filter { it.isActive }
    val endOfToday = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val today = open.filter { it.dueAt != null && it.dueAt < endOfToday }.sortedBy { it.dueAt }
    val alerts = radarAlerts.filter { it.isNotBlank() }
    return TodaySummary(
        count = today.size,
        next = today.firstOrNull()?.title,
        undated = open.count { it.dueAt == null },
        alerts = alerts.size,
        firstAlert = alerts.firstOrNull(),
    )
}
