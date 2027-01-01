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
 *  - Guardado: encode()/decode(). decode ignora pasos desconocidos y texto corrupto (da el estado inicial).
 */
enum class WelcomeStep { RADAR, SPEAK, REMINDER, TYPE_APP }

data class WelcomeState(
    val welcomeSeen: Boolean = false,
    /** La lista «Primeros pasos» se muestra en Inicio (si no está todo hecho). */
    val listShown: Boolean = false,
    val done: Set<WelcomeStep> = emptySet(),
    /** La tarjeta «¡Ya sabes usarme!» espera a mostrarse. */
    val finishedPending: Boolean = false,
    /** La persona quitó la lista con la X. */
    val dismissed: Boolean = false,
) {
    /** Primer paso sin hacer, en el orden a-d. null si están los 4. */
    val next: WelcomeStep? get() = WelcomeStep.entries.firstOrNull { it !in done }
    val count: Int get() = done.size
    val allDone: Boolean get() = done.size >= TOTAL

    /** La lista se dibuja en Inicio. */
    val visible: Boolean get() = listShown && !allDone

    /** "{0} de 4": [translate] recibe la clave y devuelve la plantilla traducida (en la UI: `{ tr(it) }`). */
    fun progressLabel(translate: (String) -> String = { it }): String = translate(WelcomeTexts.PROGRESS).replace("{0}", count.toString())

    fun complete(step: WelcomeStep): WelcomeState {
        if (step in done) return this
        val now = done + step
        return if (now.size >= TOTAL) copy(done = now, listShown = false, finishedPending = listShown) else copy(done = now)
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
            val done = fields["done"].orEmpty().split(',')
                .mapNotNull { name -> WelcomeStep.entries.firstOrNull { it.name == name.trim() } }
                .toSet()
            val full = done.size >= TOTAL
            return WelcomeState(
                welcomeSeen = fields["seen"] == "1",
                listShown = fields["list"] == "1" && !full,
                done = done,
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

    /** Bienvenida vista. [showList]: mostrar la lista en Inicio (true en «Empezar» y «Ahora no»). */
    fun markWelcomeSeen(showList: Boolean)
    fun dismissList()
    fun restart()
    fun finishedCardSeen()
}
