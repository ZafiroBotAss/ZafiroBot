package com.dremarc.zafiro.domain.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskBlocksTest {
    @Test fun splitsProseAndTask() {
        val parts = splitTasks("Claro, te lo anoto.\n```tarea\nqué: comprar pan\ncuándo: mañana a las 9\n```")
        assertEquals(TaskPart.Prose("Claro, te lo anoto."), parts[0])
        assertEquals(TaskPart.Task(TaskProposal("comprar pan", "mañana a las 9")), parts[1])
        assertEquals("comprar pan mañana a las 9", (parts[1] as TaskPart.Task).proposal.asPendingText)
    }

    @Test fun whenIsOptional() {
        val parts = splitTasks("```tarea\nque: llamar a mamá\ncuando: vacío\n```")
        assertEquals(listOf<TaskPart>(TaskPart.Task(TaskProposal("llamar a mamá"))), parts)
        assertEquals("llamar a mamá", TaskProposal("llamar a mamá").asPendingText)
    }

    @Test fun blockWithoutTitleStaysAsText() {
        val parts = splitTasks("```tarea\ncuándo: hoy\n```")
        assertTrue(parts.single() is TaskPart.Prose)
    }

    @Test fun atMostThreeTasks() {
        val block = "```tarea\nqué: x\n```\n"
        val parts = splitTasks(block.repeat(5))
        assertEquals(3, parts.count { it is TaskPart.Task })
    }

    @Test fun textWithoutBlocksIsUntouched() {
        assertEquals(listOf<TaskPart>(TaskPart.Prose("Hola")), splitTasks("Hola"))
    }

    @Test fun ruleAsksForTheBlockAndUserChoice() {
        assertTrue(TASK_RULE.contains("```tarea"))
        assertTrue(TASK_RULE.contains("nunca digas que ya quedó guardada"))
    }

    @Test fun keyTellsCardsApart() {
        val bread = TaskProposal("comprar pan")
        assertEquals(bread.key(1), TaskProposal("comprar pan").key(1))
        assertEquals(3, setOf(bread.key(1), bread.key(2), TaskProposal("comprar leche").key(1)).size)
    }
}
