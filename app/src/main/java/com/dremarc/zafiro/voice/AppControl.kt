package com.dremarc.zafiro.voice

import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.AppAccess
import com.dremarc.zafiro.system.SensitiveAppsPolicy
import com.dremarc.zafiro.system.SensitiveStepPolicy
import com.dremarc.zafiro.system.TextNormalizer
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

/** Respuesta del usuario a un paso: hacerlo, parar todo o no contestar a tiempo. */
enum class StepAnswer { YES, STOP, TIMEOUT }

/** Quien pregunta cada paso (en el teléfono: una tarjeta flotante con voz). */
interface StepConfirmer {
    /** Muestra y dice [prompt]; [warning] avisa si el paso parece enviar, pagar o borrar algo. */
    suspend fun ask(prompt: String, warning: String?): StepAnswer

    /** Igual que [ask], con el riesgo del paso para mostrarlo en la tarjeta. */
    suspend fun ask(prompt: String, warning: String?, risk: StepRisk): StepAnswer = ask(prompt, warning)

    /** Dice lo que va a hacer sin preguntar (pasos que el nivel de confirmación deja pasar). */
    fun inform(text: String) {}

    /** Quita la tarjeta y la voz al terminar. */
    fun close()
}

/**
 * El elemento real que se va a pulsar o donde se va a escribir. [label] es lo que el usuario confirma
 * (vacío si el campo no tiene nombre), [key] identifica ese mismo nodo y [other] es el texto del
 * contenedor que recibe el toque, solo para el aviso.
 */
data class StepTarget(val label: String, val key: String, val other: String = "", val password: Boolean = false)

/** Texto y descripción de un nodo pulsable, sin Android para probar la elección. */
data class NodeLabel(val text: String, val description: String, val key: String, val other: String = "")

/** Elige qué nodo es «el botón» pedido: nombre exacto o, si no, palabras completas de un único nombre. */
object TapMatcher {
    private val SPACES = Regex("\\s+")

    private fun norm(text: String) = TextNormalizer.normalize(text.replace(SPACES, " "))

    fun label(text: String, description: String): String =
        listOf(text, description).map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() }
            .distinctBy(::norm).joinToString(" · ")

    /**
     * Nombre exacto, luego palabras completas y, si no hay nada, un sinónimo (buscar/search…).
     * Si hay dos botones distintos que encajan no se adivina. El usuario confirma el nombre real.
     */
    fun choose(target: String, nodes: List<NodeLabel>): StepTarget? {
        val wanted = norm(target)
        if (wanted.isEmpty()) return null
        var found = candidates(wanted, nodes)
        if (found.isEmpty()) {
            for (alternative in synonyms(wanted)) {
                found = candidates(alternative, nodes)
                if (found.isNotEmpty()) break
            }
        }
        if (found.distinctBy { norm(label(it.text, it.description)) }.size != 1) return null
        val node = found.first()
        return StepTarget(label(node.text, node.description), node.key, node.other)
    }

    private fun candidates(wanted: String, nodes: List<NodeLabel>): List<NodeLabel> {
        nodes.firstOrNull { node ->
            listOf(node.text, node.description, label(node.text, node.description)).any { norm(it) == wanted }
        }?.let { return listOf(it) }
        val words = TextNormalizer.tokens(wanted)
        if (words.isEmpty()) return emptyList()
        return nodes.filter { n ->
            listOf(n.text, n.description).any { TextNormalizer.tokens(it).windowed(words.size).contains(words) }
        }
    }

    /** Otros nombres del mismo botón en es/en/pt/fr; solo para una palabra suelta. */
    internal fun synonyms(wanted: String): List<String> {
        val words = TextNormalizer.tokens(wanted)
        if (words.size != 1) return emptyList()
        return SYNONYMS.firstOrNull { words[0] in it }?.filter { it != words[0] }.orEmpty()
    }

    private val SYNONYMS = listOf(
        listOf("buscar", "busca", "busqueda", "search", "pesquisar", "pesquisa", "rechercher", "recherche"),
        listOf("atras", "volver", "back", "voltar", "retour"),
        listOf("siguiente", "next", "proximo", "suivant"),
        listOf("cancelar", "cancel", "annuler"),
        listOf("cerrar", "close", "fechar", "fermer"),
        listOf("inicio", "home", "accueil"),
        listOf("ajustes", "configuracion", "settings", "configuracoes", "parametres", "reglages"),
        listOf("reproducir", "play", "reproduzir", "lire"),
        listOf("pausa", "pausar", "pause"),
        listOf("perfil", "profile", "profil"),
        listOf("biblioteca", "library", "bibliotheque"),
        listOf("guardar", "save", "salvar", "enregistrer"),
        listOf("compartir", "share", "compartilhar", "partager"),
        listOf("mas", "more", "plus"),
    )
}

/** La pantalla del teléfono vista por el control de apps. */
interface AppScreen {
    fun activePackage(): String?
    fun access(packageName: String?): AppAccess

    /** El nodo real de un paso de pulsar o escribir; null si no está en pantalla. */
    suspend fun locate(step: AppStep): StepTarget?

    /** Hace el paso solo sobre [target], el mismo que se confirmó. */
    suspend fun perform(step: AppStep, target: StepTarget?): Boolean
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
    fun summary(app: String, steps: List<AppStep>, level: ConfirmationLevel = ConfirmationLevel.EVERY_STEP): String = when (level) {
        ConfirmationLevel.EVERY_STEP -> tr("¿Controlo {0}? Te pediré un sí antes de cada paso ({1} en total).", app, steps.size)
        ConfirmationLevel.RISKY_ONLY -> tr("¿Controlo {0}? Son {1} pasos; te pediré un sí antes de pulsar o escribir.", app, steps.size)
        ConfirmationLevel.ONE_PER_PLAN -> tr("¿Controlo {0}? Son {1} pasos; con este sí hago los sencillos y te pregunto los delicados.", app, steps.size)
    }

    /** Lo que se dice al hacer un paso sin preguntar. */
    fun doing(step: AppStep, app: String, target: StepTarget? = null): String = when (step.kind) {
        AppStepKind.TAP -> tr("Pulso «{0}» en {1}.", shown(target?.label ?: step.target), app)
        AppStepKind.TYPE -> tr("Escribo «{0}» en {1}.", step.text, app)
        AppStepKind.SCROLL_DOWN -> tr("Bajo la pantalla en {0}.", app)
        AppStepKind.SCROLL_UP -> tr("Subo la pantalla en {0}.", app)
        AppStepKind.BACK -> tr("Vuelvo atrás en {0}.", app)
    }

    /** Lo que se muestra y se dice antes de un paso, con el nombre real del botón o campo. */
    fun describe(step: AppStep, app: String, target: StepTarget? = null): String = when (step.kind) {
        AppStepKind.TAP -> tr("Voy a pulsar «{0}» en {1}. ¿Sí?", shown(target?.label ?: step.target), app)
        AppStepKind.TYPE -> describeTyping(step, app, shown(target?.label.orEmpty()))
        AppStepKind.SCROLL_DOWN -> tr("Voy a bajar la pantalla en {0}. ¿Sí?", app)
        AppStepKind.SCROLL_UP -> tr("Voy a subir la pantalla en {0}. ¿Sí?", app)
        AppStepKind.BACK -> tr("Voy a volver atrás en {0}. ¿Sí?", app)
    }

    private fun describeTyping(step: AppStep, app: String, field: String): String = when {
        field.isEmpty() && step.submit -> tr("Voy a escribir «{0}» en un campo sin nombre de {1} y pulsar Intro. ¿Sí?", step.text, app)
        field.isEmpty() -> tr("Voy a escribir «{0}» en un campo sin nombre de {1}. ¿Sí?", step.text, app)
        step.submit -> tr("Voy a escribir «{0}» en el campo «{1}» de {2} y pulsar Intro. ¿Sí?", step.text, field, app)
        else -> tr("Voy a escribir «{0}» en el campo «{1}» de {2}. ¿Sí?", step.text, field, app)
    }

    private fun shown(label: String) = if (label.length <= MAX_SHOWN) label else label.take(MAX_SHOWN) + "…"

    /** Aviso extra si el paso parece enviar, pagar, publicar, borrar o aceptar algo. */
    fun warning(step: AppStep, target: StepTarget? = null): String? {
        val words = when (step.kind) {
            AppStepKind.TAP -> listOf(step.target, target?.label.orEmpty(), target?.other.orEmpty())
            AppStepKind.TYPE -> listOf(step.text)
            else -> return null
        }
        if (words.none(::isSensitive) && !step.submit) return null
        return tr("Ojo: este paso puede enviar, pagar, publicar o borrar algo.")
    }

    private fun isSensitive(text: String): Boolean =
        SensitiveStepPolicy.matchSensitiveWord(text) != null || TextNormalizer.tokens(text).any { it in ACCEPT_WORDS }

    /** Solo para el control de apps: en otros usos darían demasiados avisos. */
    private val ACCEPT_WORDS = setOf(
        "confirmar", "confirma", "confirm", "confirmer", "aceptar", "acepta", "accept", "aceitar", "accepter", "ok", "okay",
    )

    private const val MAX_SHOWN = 120

    private val SPACES = Regex("\\s+")
}

/** Resumen de una ejecución para el registro de auditoría: nivel, pasos hechos y cuántos sin preguntar. */
data class AppControlReport(val level: ConfirmationLevel, val total: Int, val done: Int, val skipped: Int, val ok: Boolean)

/**
 * Hace los pasos de uno en uno: cada uno se pregunta antes y solo se hace con un sí. Para todo si el
 * usuario dice parar, si cambia de app, si la app deja de estar permitida, si un paso falla o si se acaba
 * el tiempo. De la pantalla solo dice el nombre del botón o campo que se va a tocar, y no lo guarda.
 */
class AppControlRunner(
    private val screen: AppScreen,
    private val confirmer: StepConfirmer,
    private val clock: () -> Long = System::currentTimeMillis,
    private val waitMs: Long = 5_000,
    private val settleMs: Long = 700,
    private val timeLimitMs: Long = AppControlPlan.TIME_LIMIT_MS,
    private val level: ConfirmationLevel = ConfirmationLevel.EVERY_STEP,
    private val report: (AppControlReport) -> Unit = {},
) {
    private var done = 0
    private var skipped = 0

    suspend fun run(app: String, packageName: String, steps: List<AppStep>): ActionResult {
        done = 0
        skipped = 0
        return runSteps(app, packageName, steps).also { report(AppControlReport(level, steps.size, done, skipped, it.ok)) }
    }

    private suspend fun runSteps(app: String, packageName: String, steps: List<AppStep>): ActionResult {
        if (steps.isEmpty() || steps.size > AppControlPlan.MAX_STEPS) return ActionResult(false, tr("No he entendido la orden."))
        val start = clock()
        try {
            for (step in steps) {
                if (clock() - start > timeLimitMs) return stopped(tr("Se acabó el tiempo y me detuve."), done)
                if (!waitForApp(packageName)) return stopped(tr("{0} ya no está en pantalla y me detuve.", app), done)
                problem(app, packageName)?.let { return stopped(it, done) }
                var target: StepTarget? = null
                if (step.kind == AppStepKind.TAP || step.kind == AppStepKind.TYPE) {
                    target = find(step) ?: return stopped(failure(step), done)
                    if (step.kind == AppStepKind.TYPE && target.password) {
                        return stopped(tr("No escribo en campos de contraseña y me detuve."), done)
                    }
                }
                val warning = AppControlPlan.warning(step, target)
                if (ConfirmationPolicy.mustAsk(level, step, sensitive = warning != null)) {
                    val risk = ConfirmationPolicy.risk(step, sensitive = warning != null)
                    when (confirmer.ask(AppControlPlan.describe(step, app, target), warning, risk)) {
                        StepAnswer.YES -> Unit
                        StepAnswer.STOP -> return stopped(tr("Me detengo."), done, ok = true)
                        StepAnswer.TIMEOUT -> return stopped(tr("No respondiste a tiempo y me detuve."), done, ok = true)
                    }
                } else {
                    skipped++
                    confirmer.inform(AppControlPlan.doing(step, app, target))
                }
                // Mientras se preguntaba el usuario pudo cambiar de app: se comprueba otra vez.
                if (clock() - start > timeLimitMs) return stopped(tr("Se acabó el tiempo y me detuve."), done)
                problem(app, packageName)?.let { return stopped(it, done) }
                if (!screen.perform(step, target) && !retry(app, packageName, step, target)) return stopped(failure(step), done)
                done++
                delay(settleMs)
            }
        } finally {
            confirmer.close()
        }
        return ActionResult(true, tr("Listo, terminé en {0}.", app), detail = "")
    }

    private fun problem(app: String, packageName: String): String? {
        val active = screen.activePackage()
        if (active != packageName) return tr("{0} ya no está en pantalla y me detuve.", app)
        return when (screen.access(active)) {
            AppAccess.ALLOWED -> null
            AppAccess.BLOCKED -> tr("Por seguridad no controlo {0}.", app)
            AppAccess.SENSITIVE -> SensitiveAppsPolicy.refusal(app)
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

    /**
     * Un toque o texto que falló se intenta una vez más tras esperar, solo si el mismo nodo que se
     * confirmó sigue en pantalla y la app sigue permitida.
     */
    private suspend fun retry(app: String, packageName: String, step: AppStep, target: StepTarget?): Boolean {
        if (target == null) return false
        delay(settleMs)
        if (problem(app, packageName) != null) return false
        val again = screen.locate(step) ?: return false
        if (again.key != target.key || again.password) return false
        return screen.perform(step, target)
    }

    /** La app puede estar cargando: se busca durante unos segundos. */
    private suspend fun find(step: AppStep): StepTarget? {
        val until = clock() + waitMs
        while (true) {
            screen.locate(step)?.let { return it }
            if (clock() >= until) return null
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
