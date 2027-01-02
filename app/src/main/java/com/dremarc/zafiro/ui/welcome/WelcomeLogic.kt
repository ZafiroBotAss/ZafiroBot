package com.dremarc.zafiro.ui.welcome

import com.dremarc.zafiro.domain.welcome.WelcomeStep
import com.dremarc.zafiro.domain.welcome.WelcomeTexts

/** Apps que se sugieren, en este orden, cuando YouTube no está instalada (nombres exactos del lanzador). */
internal val FallbackTypeApps: List<String> = listOf(
    "Chrome", "Calculadora", "Calculator", "Cámara", "Camera", "Reloj", "Clock", "Ajustes", "Settings", "Mapas", "Maps",
)

private const val MAX_APP_NAME = 24

/**
 * Frase para el paso «Abre una app escribiendo». Con YouTube instalada es «abre YouTube»; si no, «abre <app>»
 * con una app que sí esté en [installed] (nombres de las apps con icono de lanzador). Sin ninguna, la frase por defecto.
 */
internal fun typeAppPhrase(installed: List<String>): String {
    val names = installed.map { it.trim() }.filter { it.isNotEmpty() && !it.equals("Zafiro", ignoreCase = true) }
    if (names.any { it.equals("YouTube", ignoreCase = true) }) return WelcomeTexts.PHRASE_TYPE_APP
    val pick = FallbackTypeApps.firstNotNullOfOrNull { wanted -> names.firstOrNull { it.equals(wanted, ignoreCase = true) } }
        ?: names.firstOrNull { it.length <= MAX_APP_NAME }
        ?: return WelcomeTexts.PHRASE_TYPE_APP
    return "abre $pick"
}

/** Android 13 o más pide permiso para mostrar avisos; sin él un recordatorio no podría avisar. */
internal fun needsNotificationPermission(sdk: Int, granted: Boolean): Boolean = sdk >= 33 && !granted

/** Frase que se muestra como pista en el panel de voz para [step] (solo los pasos que se dicen). */
internal fun voiceHintKey(step: WelcomeStep?): String? = when (step) {
    WelcomeStep.SPEAK, WelcomeStep.REMINDER -> WelcomeTexts.phrase(step)
    else -> null
}
