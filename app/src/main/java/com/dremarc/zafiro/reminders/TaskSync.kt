package com.dremarc.zafiro.reminders

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Punto de enganche para copiar las tareas a otro servicio (por ejemplo Google Tasks).
 * Zafiro no se conecta a nada por sí solo: quien haga la conexión registra aquí su destino.
 * Los avisos llegan después de guardar en el teléfono; si el destino falla, la tarea local queda igual.
 */
interface TaskSyncTarget {
    /** Nombre corto para mostrar, por ejemplo "Google Tasks". */
    val name: String

    /** Se creó o cambió una tarea (también al marcarla hecha). */
    fun changed(task: PendingTask)

    /** Se borró una tarea. */
    fun removed(id: String)
}

object TaskSyncHub : TaskSyncTarget {
    private val targets = CopyOnWriteArrayList<TaskSyncTarget>()

    override val name: String = "hub"

    fun register(target: TaskSyncTarget) {
        if (targets.none { it === target }) targets += target
    }

    fun unregister(target: TaskSyncTarget) {
        targets.remove(target)
    }

    fun registered(): List<TaskSyncTarget> = targets.toList()

    override fun changed(task: PendingTask) = targets.forEach { runCatching { it.changed(task) } }

    override fun removed(id: String) = targets.forEach { runCatching { it.removed(id) } }
}
