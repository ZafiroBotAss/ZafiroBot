package com.dremarc.zafiro.domain.welcome

import kotlinx.coroutines.flow.StateFlow

/*
 * API de la guía de bienvenida (puro Kotlin, sin tipos de Android; todo se prueba en la JVM).
 *
 *  - [WelcomeStep]: los 4 pasos, en el orden a-d. Se pueden hacer en cualquier orden.
 *  - [WelcomeState]: estado inmutable. Transiciones puras: complete, markWelcomeSeen, dismissList,
 *    restart, finishedCardSeen. Lecturas: next, count, progressLabel, visible, allDone.
 *  - [WelcomeStart.shouldCountAsSeen]: decide si una instalación cuenta como "bienvenida ya vista".
 *  - [WelcomeProgress]: lo que el resto de la app usa (marcar un paso, ver el estado, pulsar X...).
 *  - [WelcomeTexts]: TODOS los textos. Son claves en español: la UI las muestra con tr(clave).
 *  - [WelcomeAnswers.answer]: respuestas fijas de chat y voz, antes de elegir IA. Devuelve textos
 *    clave (el chat hace tr(text) y tr(button.label)) y, si el botón es SHOW_GUIDE, el llamador hace restart().
 *  - [QwenGuide]: bloque de instrucciones solo para Qwen (ver LocalPrompt).
 *
 * Reglas del estado:
 *  - Un paso solo se marca con complete(step) cuando se hizo de verdad. Se puede marcar aunque la lista
 *    esté oculta (X o aún sin bienvenida): queda guardado, por si la persona reinicia la guía.
 *  - Al completar el 4.º paso: la lista se oculta y, si estaba visible, finishedPending = true (tarjeta
 *    «¡Ya sabes usarme!»). Si la persona la había quitado con la X, no hay tarjeta.
 *  - markWelcomeSeen(showList): "Empezar" y "Ahora no" llaman con true (los dos van a Inicio con la lista);
 *    quien ya tenía historia (ver WelcomeStart) llama con false.
 *  - restart(): lista visible otra vez en 0 de 4, sin tarjeta pendiente. No reinstala nada.
 *  - skip(step): «Saltar». El paso queda en [WelcomeState.skipped], separado de [WelcomeState.done]: no se
 *    dice que se hizo. El «{n} de 4» cuenta hechos + saltados y la lista termina cuando ninguno queda por resolver.
 *  - Fallos: [WelcomeFailure] (solo en memoria, no se guarda); ver [WelcomeProgress.reportFailure].
 *  - Guardado: encode()/decode(). decode ignora pasos desconocidos y texto corrupto (da el estado inicial).
 */
enum class WelcomeStep { RADAR, SPEAK, REMINDER, TYPE_APP }

data class WelcomeState(
    val welcomeSeen: Boolean = false,
    /** La lista «Primeros pasos» se muestra en Inicio (si no está todo hecho). */
    val listShown: Boolean = false,
    val done: Set<WelcomeStep> = emptySet(),
    /**
     * Pasos que la persona saltó con «Saltar». NO cuentan como hechos (no se tachan como hechos ni
     * se dice que se probaron), pero SÍ cuentan para el «{n} de 4» y para terminar la lista, para que
     * nadie se quede atascado en un paso que no puede hacer. Si luego lo hace de verdad, pasa a [done].
     */
    val skipped: Set<WelcomeStep> = emptySet(),
    /** La tarjeta «¡Ya sabes usarme!» espera a mostrarse. */
    val finishedPending: Boolean = false,
    /** La persona quitó la lista con la X. */
    val dismissed: Boolean = false,
) {
    /** Primer paso sin hacer ni saltar, en el orden a-d. null si no queda ninguno. */
    val next: WelcomeStep? get() = WelcomeStep.entries.firstOrNull { it !in done && it !in skipped }

    /** Pasos resueltos: hechos + saltados (es lo que cuenta «{n} de 4»). */
    val count: Int get() = (done + skipped).size

    /** No queda ningún paso por resolver (hechos o saltados). */
    val allDone: Boolean get() = count >= TOTAL

    /** La lista se dibuja en Inicio. */
    val visible: Boolean get() = listShown && !allDone

    /** "{0} de 4": [translate] recibe la clave y devuelve la plantilla traducida (en la UI: `{ tr(it) }`). */
    fun progressLabel(translate: (String) -> String = { it }): String = translate(WelcomeTexts.PROGRESS).replace("{0}", count.toString())

    fun complete(step: WelcomeStep): WelcomeState = resolve(step, done = done + step, skipped = skipped - step, changed = step !in done)

    /** «Saltar»: el paso cuenta para terminar pero no se marca como hecho. Un paso ya hecho no se toca. */
    fun skip(step: WelcomeStep): WelcomeState =
        resolve(step, done = done, skipped = skipped + step, changed = step !in done && step !in skipped)

    private fun resolve(step: WelcomeStep, done: Set<WelcomeStep>, skipped: Set<WelcomeStep>, changed: Boolean): WelcomeState {
        if (!changed) return this
        val finished = (done + skipped).size >= TOTAL
        return if (finished) {
            copy(done = done, skipped = skipped, listShown = false, finishedPending = listShown)
        } else {
            copy(done = done, skipped = skipped)
        }
    }

    fun markWelcomeSeen(showList: Boolean = true): WelcomeState = copy(welcomeSeen = true, listShown = listShown || (showList && !allDone))

    fun dismissList(): WelcomeState = copy(listShown = false, dismissed = true, finishedPending = false)

    fun restart(): WelcomeState = WelcomeState(welcomeSeen = true, listShown = true)

    fun finishedCardSeen(): WelcomeState = if (finishedPending) copy(finishedPending = false) else this

    /** Texto corto y estable para guardar en un solo valor de preferencias. */
    fun encode(): String = listOf(
        "v=1",
        "seen=${flag(welcomeSeen)}",
        "list=${flag(listShown)}",
        "fin=${flag(finishedPending)}",
        "dis=${flag(dismissed)}",
        "done=${done.sortedBy { it.ordinal }.joinToString(",") { it.name }}",
        "skip=${skipped.sortedBy { it.ordinal }.joinToString(",") { it.name }}",
    ).joinToString(";")

    companion object {
        const val TOTAL = 4

        private fun flag(value: Boolean) = if (value) "1" else "0"

        /** Nunca lanza: lo ilegible da el estado inicial y los pasos que ya no existen se ignoran. */
        fun decode(raw: String?): WelcomeState {
            if (raw.isNullOrBlank()) return WelcomeState()
            val fields = raw.split(';').mapNotNull { part ->
                val at = part.indexOf('=')
                if (at <= 0) null else part.substring(0, at).trim() to part.substring(at + 1).trim()
            }.toMap()
            if (fields.isEmpty()) return WelcomeState()
            fun steps(key: String) = fields[key].orEmpty().split(',')
                .mapNotNull { name -> WelcomeStep.entries.firstOrNull { it.name == name.trim() } }
                .toSet()
            val done = steps("done")
            // Un campo «skip» ausente (formato anterior) es vacío; un paso hecho nunca está también saltado.
            val skipped = steps("skip") - done
            val full = (done + skipped).size >= TOTAL
            return WelcomeState(
                welcomeSeen = fields["seen"] == "1",
                listShown = fields["list"] == "1" && !full,
                done = done,
                skipped = skipped,
                finishedPending = fields["fin"] == "1",
                dismissed = fields["dis"] == "1",
            )
        }
    }
}

/** Decide si una instalación cuenta como "bienvenida ya vista". */
object WelcomeStart {
    /**
     * Una instalación nueva ve la bienvenida una vez. Si ya hay chats, pendientes o ajustes guardados,
     * o no es una instalación nueva (es una actualización), cuenta como vista.
     */
    fun shouldCountAsSeen(hasChats: Boolean, hasPending: Boolean, hasSavedSettings: Boolean, isFreshInstall: Boolean): Boolean =
        hasChats || hasPending || hasSavedSettings || !isFreshInstall

    /** Una instalación es nueva si la primera instalación y la última actualización coinciden. */
    fun isFreshInstall(firstInstallTime: Long, lastUpdateTime: Long): Boolean = firstInstallTime == lastUpdateTime
}

/** Lo que el resto de la app necesita de la guía. Las implementaciones guardan con [WelcomeState.encode]. */
interface WelcomeProgress {
    val state: StateFlow<WelcomeState>
    fun complete(step: WelcomeStep)

    /** «Saltar» un paso sin marcarlo como hecho (ver [WelcomeState.skip]). Borra su fallo. */
    fun skip(step: WelcomeStep)

    /** Último fallo por paso, solo en memoria. Se borra al completar o saltar el paso o al tocar la fila otra vez. */
    val failures: StateFlow<Map<WelcomeStep, WelcomeFailure>>

    /** Guarda por qué falló [step]. [reason] es una clave de [WelcomeTexts] (FAIL_*); otra cosa se cambia por la genérica. */
    fun reportFailure(step: WelcomeStep, reason: String)

    /** Quita el fallo de [step] (la persona volvió a tocar la fila). */
    fun clearFailure(step: WelcomeStep)

    /** Bienvenida vista. [showList]: mostrar la lista en Inicio (true en «Empezar» y «Ahora no»). */
    fun markWelcomeSeen(showList: Boolean)
    fun dismissList()
    fun restart()
    fun finishedCardSeen()
}

/** Por qué falló un paso, en palabras simples. [reason] es una clave en español (la UI hace tr(reason)). */
data class WelcomeFailure(val step: WelcomeStep, val reason: String)

/** Operaciones puras sobre el mapa de últimos fallos (lo que guarda WelcomeStore en memoria). */
object WelcomeFailures {
    fun report(current: Map<WelcomeStep, WelcomeFailure>, step: WelcomeStep, reason: String): Map<WelcomeStep, WelcomeFailure> =
        current + (step to WelcomeFailure(step, WelcomeTexts.knownReason(reason)))

    fun clear(current: Map<WelcomeStep, WelcomeFailure>, step: WelcomeStep): Map<WelcomeStep, WelcomeFailure> =
        if (step in current) current - step else current
}
