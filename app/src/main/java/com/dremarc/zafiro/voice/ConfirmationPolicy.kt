package com.dremarc.zafiro.voice

import com.dremarc.zafiro.i18n.tr

/** Cuánto pregunta el control de apps. Lo elige el dueño en Ajustes → Control de apps. */
enum class ConfirmationLevel { EVERY_STEP, RISKY_ONLY, ONE_PER_PLAN }

/** Riesgo de un paso: leer o moverse, tocar algo, o algo que puede enviar, pagar, borrar o salir de la app. */
enum class StepRisk { LOW, MEDIUM, HIGH }

/**
 * Decide si un paso se pregunta. Pura y sin Android. Lo que ningún nivel cambia (lista de apps,
 * bloqueos, campo de contraseña, pantalla bloqueada, límites de pasos y tiempo) lo revisa el
 * [AppControlRunner] antes de llegar aquí.
 */
object ConfirmationPolicy {

    /** [sensitive]: el paso coincide con palabras como enviar, pagar o borrar ([AppControlPlan.warning]). */
    fun risk(step: AppStep, sensitive: Boolean): StepRisk = when {
        sensitive || step.submit -> StepRisk.HIGH
        step.kind == AppStepKind.TAP || step.kind == AppStepKind.TYPE -> StepRisk.MEDIUM
        else -> StepRisk.LOW
    }

    /** true = hay que preguntar este paso con la tarjeta (botón), aunque el plan ya tenga un sí. */
    fun mustAsk(level: ConfirmationLevel, step: AppStep, sensitive: Boolean): Boolean {
        if (sensitive || step.submit) return true
        return when (level) {
            ConfirmationLevel.EVERY_STEP -> true
            ConfirmationLevel.RISKY_ONLY -> step.kind == AppStepKind.TAP || step.kind == AppStepKind.TYPE
            // Escribir siempre pregunta; volver atrás puede sacar de la app.
            ConfirmationLevel.ONE_PER_PLAN -> step.kind == AppStepKind.TYPE || step.kind == AppStepKind.BACK
        }
    }

    /** Etiqueta del riesgo en la tarjeta del paso. */
    fun label(risk: StepRisk): String = when (risk) {
        StepRisk.LOW -> tr("Riesgo bajo")
        StepRisk.MEDIUM -> tr("Riesgo medio")
        StepRisk.HIGH -> tr("Riesgo alto")
    }

    fun title(level: ConfirmationLevel): String = when (level) {
        ConfirmationLevel.EVERY_STEP -> tr("Cada paso")
        ConfirmationLevel.RISKY_ONLY -> tr("Solo pasos con riesgo")
        ConfirmationLevel.ONE_PER_PLAN -> tr("Un sí por plan")
    }

    /** Explicación sencilla de cada nivel para Ajustes. */
    fun explain(level: ConfirmationLevel): String = when (level) {
        ConfirmationLevel.EVERY_STEP -> tr("Te pregunto antes de cada paso, también antes de bajar la pantalla o volver atrás. Es lo más seguro.")
        ConfirmationLevel.RISKY_ONLY -> tr("Pulsar, escribir y enviar siempre te los pregunto. Bajar, subir y volver atrás los hago solo y te aviso en voz alta.")
        ConfirmationLevel.ONE_PER_PLAN -> tr("Con un sí al plan hago los pasos sencillos. Escribir, enviar, volver atrás (puede salir de la app) y lo que parezca pagar, enviar o borrar te lo sigo preguntando.")
    }

    fun parse(name: String?): ConfirmationLevel =
        ConfirmationLevel.entries.firstOrNull { it.name == name } ?: ConfirmationLevel.EVERY_STEP
}
