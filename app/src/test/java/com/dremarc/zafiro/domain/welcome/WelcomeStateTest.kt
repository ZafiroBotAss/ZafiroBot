package com.dremarc.zafiro.domain.welcome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeStateTest {
    private val fresh = WelcomeState(active = true)

    @Test
    fun `una persona nueva ve la lista con todas las tareas pendientes`() {
        assertTrue(fresh.visible)
        assertEquals(WelcomeTask.entries.toList(), fresh.pending)
    }

    @Test
    fun `quien ya usaba la app no ve la lista`() {
        assertFalse(WelcomeState(active = false).visible)
    }

    @Test
    fun `una tarea hecha se tacha pero la lista sigue hasta terminar`() {
        val next = fresh.complete(WelcomeTask.TALK)
        assertTrue(next.visible)
        assertEquals(listOf(WelcomeTask.RADAR), next.pending)
    }

    @Test
    fun `con todas las tareas hechas la lista desaparece`() {
        val done = WelcomeTask.entries.fold(fresh) { state, task -> state.complete(task) }
        assertFalse(done.visible)
        assertTrue(done.pending.isEmpty())
    }

    @Test
    fun `marcar dos veces la misma tarea no cambia nada`() {
        val once = fresh.complete(WelcomeTask.RADAR)
        assertSame(once, once.complete(WelcomeTask.RADAR))
    }

    @Test
    fun `lo guardado se lee igual y ignora tareas que ya no existen`() {
        val saved = fresh.complete(WelcomeTask.TALK).complete(WelcomeTask.RADAR).encodeDone()
        assertEquals(setOf(WelcomeTask.TALK, WelcomeTask.RADAR), WelcomeState.decodeDone(saved))
        assertEquals(setOf(WelcomeTask.TALK), WelcomeState.decodeDone("TALK,TAREA_VIEJA, "))
        assertEquals(emptySet<WelcomeTask>(), WelcomeState.decodeDone(null))
        assertEquals(emptySet<WelcomeTask>(), WelcomeState.decodeDone(""))
    }

    @Test
    fun `solo una instalacion nueva estrena la lista`() {
        assertTrue(WelcomeState.isFreshInstall(firstInstallTime = 1000, lastUpdateTime = 1000))
        assertFalse(WelcomeState.isFreshInstall(firstInstallTime = 1000, lastUpdateTime = 5000))
    }

    @Test
    fun `cada tarea tiene titulo y detalle`() {
        WelcomeTask.entries.forEach {
            assertTrue(WelcomeTexts.title(it).isNotBlank())
            assertTrue(WelcomeTexts.detail(it).isNotBlank())
        }
    }
}
