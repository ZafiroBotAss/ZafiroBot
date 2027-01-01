package com.dremarc.zafiro.domain.welcome

import kotlinx.coroutines.flow.StateFlow

/** Tareas de la lista de bienvenida. Para añadir una: agrégala aquí, en [WelcomeTexts] y engánchala donde de verdad se haga. */
enum class WelcomeTask { TALK, RADAR }

/**
 * Estado de la lista de bienvenida. [active] es false para quien ya usaba la app antes de que existiera la lista.
 * Una tarea solo entra en [done] cuando se hizo de verdad (respuesta recibida, datos del Radar en pantalla).
 */
data class WelcomeState(
    val active: Boolean = false,
    val done: Set<WelcomeTask> = emptySet(),
) {
    val pending: List<WelcomeTask> get() = WelcomeTask.entries.filter { it !in done }

    /** Con todas hechas la lista desaparece. */
    val visible: Boolean get() = active && pending.isNotEmpty()

    fun complete(task: WelcomeTask): WelcomeState = if (task in done) this else copy(done = done + task)

    fun encodeDone(): String = done.joinToString(",") { it.name }

    companion object {
        /** Ignora nombres que ya no existen: una versión futura puede quitar tareas sin romper lo guardado. */
        fun decodeDone(raw: String?): Set<WelcomeTask> = raw.orEmpty().split(',')
            .mapNotNull { name -> WelcomeTask.entries.firstOrNull { it.name == name.trim() } }
            .toSet()

        /** Solo una instalación nueva estrena la lista: al actualizar, la instalación ya tiene historia. */
        fun isFreshInstall(firstInstallTime: Long, lastUpdateTime: Long): Boolean = firstInstallTime == lastUpdateTime
    }
}

/** Lo que el resto de la app necesita: marcar una tarea como hecha y ver el estado. */
interface WelcomeProgress {
    val state: StateFlow<WelcomeState>
    fun complete(task: WelcomeTask)
}
