package com.dremarc.zafiro.voice

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AppAccess
import com.dremarc.zafiro.system.SensitiveStepPolicy
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** Lo que se puede hacer dentro de una app permitida. Nada más: ni gestos libres ni coordenadas. */
enum class AppStepKind { TAP, TYPE, SCROLL_DOWN, SCROLL_UP, BACK }

/** Un paso del plan. [target] es el texto visible del botón; [text] lo que se escribe. */
data class AppStep(
    val kind: AppStepKind,
    val target: String = "",
    val text: String = "",
    val submit: Boolean = false,
)

/** Respuesta del usuario a un paso: hacerlo o parar todo. */
enum class StepAnswer { YES, STOP }

/** Quien pregunta cada paso (en el teléfono: una tarjeta flotante con voz). */
interface StepConfirmer {
    /** Muestra y dice [prompt]; [warning] avisa si el paso parece enviar, pagar o borrar algo. */
    suspend fun ask(prompt: String, warning: String?): StepAnswer

    /** Quita la tarjeta y la voz al terminar. */
    fun close()
}

/** La pantalla del teléfono vista por el control de apps. */
interface AppScreen {
    fun activePackage(): String?
    fun access(packageName: String?): AppAccess
    suspend fun perform(step: AppStep): Boolean
}

/** Plan de pasos dentro de otra app: lectura estricta del JSON de la IA y textos que ve el usuario. */
object AppControlPlan {
    const val MAX_STEPS = 8
    const val MAX_TARGET = 60
    const val MAX_TEXT = 200
    const val TIME_LIMIT_MS = 120_000L

    /** Pasos válidos o null: un paso roto anula el plan entero, como en los planes de varias órdenes. */
    fun parseSteps(array: JsonArray?): List<AppStep>? {
        if (array == null || array.isEmpty() || array.size > MAX_STEPS) return null
        return array.map { item -> parseStep(item as? JsonObject ?: return null) ?: return null }
    }

    private fun parseStep(item: JsonObject): AppStep? {
        fun text(key: String) = (item[key] as? JsonPrimitive)?.contentOrNull?.replace(SPACES, " ")?.trim().orEmpty()
        return when (text("do").lowercase()) {
            "tap" -> text("target").takeIf { it.isNotEmpty() && it.length <= MAX_TARGET }
                ?.let { AppStep(AppStepKind.TAP, target = it) }
            "type" -> text("text").takeIf { it.isNotEmpty() && it.length <= MAX_TEXT }?.let {
                AppStep(AppStepKind.TYPE, text = it, submit = (item["submit"] as? JsonPrimitive)?.booleanOrNull == true)
            }
            "scroll" -> when (text("direction").lowercase()) {
                "up", "arriba" -> AppStep(AppStepKind.SCROLL_UP)
                "", "down", "abajo" -> AppStep(AppStepKind.SCROLL_DOWN)
                else -> null
            }
            "back" -> AppStep(AppStepKind.BACK)
            else -> null
        }
    }

    /** Lo que se pregunta en el panel antes de empezar. */
    fun summary(app: String, steps: List<AppStep>): String =
        tr("¿Controlo {0}? Te pediré un sí antes de cada paso ({1} en total).", app, steps.size)

    /** Lo que se muestra y se dice antes de un paso. */
    fun describe(step: AppStep, app: String): String = when (step.kind) {
        AppStepKind.TAP -> tr("Voy a pulsar «{0}» en {1}. ¿Sí?", step.target, app)
        AppStepKind.TYPE -> if (step.submit) tr("Voy a escribir «{0}» en {1} y pulsar Intro. ¿Sí?", step.text, app)
        else tr("Voy a escribir «{0}» en {1}. ¿Sí?", step.text, app)
        AppStepKind.SCROLL_DOWN -> tr("Voy a bajar la pantalla en {0}. ¿Sí?", app)
        AppStepKind.SCROLL_UP -> tr("Voy a subir la pantalla en {0}. ¿Sí?", app)
        AppStepKind.BACK -> tr("Voy a volver atrás en {0}. ¿Sí?", app)
    }

    /** Aviso extra si el paso parece enviar, pagar, publicar o borrar algo. */
    fun warning(step: AppStep): String? {
        val words = when (step.kind) {
            AppStepKind.TAP -> step.target
            AppStepKind.TYPE -> step.text
            else -> return null
        }
        if (SensitiveStepPolicy.matchSensitiveWord(words) == null && !step.submit) return null
        return tr("Ojo: este paso puede enviar, pagar, publicar o borrar algo.")
    }

    private val SPACES = Regex("\\s+")
}

/**
 * Hace los pasos de uno en uno: cada uno se pregunta antes y solo se hace con un sí. Para todo si el
 * usuario dice parar, si cambia de app, si la app deja de estar permitida, si un paso falla o si se acaba
 * el tiempo. Nunca guarda ni dice lo que hay en la pantalla.
 */
class AppControlRunner(
    private val screen: AppScreen,
    private val confirmer: StepConfirmer,
    private val clock: () -> Long = System::currentTimeMillis,
    private val waitMs: Long = 5_000,
    private val settleMs: Long = 700,
    private val timeLimitMs: Long = AppControlPlan.TIME_LIMIT_MS,
) {
    suspend fun run(app: String, packageName: String, steps: List<AppStep>): ActionResult {
        if (steps.isEmpty() || steps.size > AppControlPlan.MAX_STEPS) return ActionResult(false, tr("No he entendido la orden."))
        val start = clock()
        var done = 0
        try {
            for (step in steps) {
                if (clock() - start > timeLimitMs) return stopped(tr("Se acabó el tiempo y me detuve."), done)
                if (!waitForApp(packageName)) return stopped(tr("{0} ya no está en pantalla y me detuve.", app), done)
                problem(app, packageName)?.let { return stopped(it, done) }
                if (confirmer.ask(AppControlPlan.describe(step, app), AppControlPlan.warning(step)) != StepAnswer.YES) {
                    return stopped(tr("Me detengo."), done, ok = true)
                }
                // Mientras se preguntaba el usuario pudo cambiar de app: se comprueba otra vez.
                if (clock() - start > timeLimitMs) return stopped(tr("Se acabó el tiempo y me detuve."), done)
                problem(app, packageName)?.let { return stopped(it, done) }
                if (!screen.perform(step)) return stopped(failure(step), done)
                done++
                delay(settleMs)
            }
        } finally {
            confirmer.close()
        }
        return ActionResult(true, tr("Listo, terminé en {0}.", app))
    }

    private fun problem(app: String, packageName: String): String? {
        val active = screen.activePackage()
        if (active != packageName) return tr("{0} ya no está en pantalla y me detuve.", app)
        return when (screen.access(active)) {
            AppAccess.ALLOWED -> null
            AppAccess.BLOCKED -> tr("Por seguridad no controlo {0}.", app)
            AppAccess.NOT_IN_LIST, AppAccess.NO_APP -> tr("{0} no está en tu lista de apps permitidas.", app)
        }
    }

    private suspend fun waitForApp(packageName: String): Boolean {
        val until = clock() + waitMs
        while (true) {
            if (screen.activePackage() == packageName) return true
            if (clock() >= until) return false
            delay(POLL_MS)
        }
    }

    private fun failure(step: AppStep): String = when (step.kind) {
        AppStepKind.TAP -> tr("No encontré «{0}» en la pantalla y me detuve.", step.target)
        AppStepKind.TYPE -> tr("No encontré dónde escribir y me detuve.")
        else -> tr("Ese paso no funcionó y me detuve.")
    }

    private fun stopped(reason: String, done: Int, ok: Boolean = false): ActionResult =
        ActionResult(ok, if (done == 0) reason else reason + " " + tr("Pasos hechos: {0}.", done))

    private companion object {
        const val POLL_MS = 250L
    }
}
