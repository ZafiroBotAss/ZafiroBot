package com.dremarc.zafiro.voice

import com.dremarc.zafiro.system.AppAccess
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationPolicyTest {

    private val tap = AppStep(AppStepKind.TAP, target = "Buscar")
    private val type = AppStep(AppStepKind.TYPE, text = "gatos")
    private val submit = AppStep(AppStepKind.TYPE, text = "gatos", submit = true)
    private val down = AppStep(AppStepKind.SCROLL_DOWN)
    private val up = AppStep(AppStepKind.SCROLL_UP)
    private val back = AppStep(AppStepKind.BACK)
    private val all = listOf(tap, type, submit, down, up, back)

    @Test
    fun riskOfEachStep() {
        assertEquals(StepRisk.MEDIUM, ConfirmationPolicy.risk(tap, false))
        assertEquals(StepRisk.MEDIUM, ConfirmationPolicy.risk(type, false))
        assertEquals(StepRisk.HIGH, ConfirmationPolicy.risk(submit, false))
        for (step in listOf(down, up, back)) assertEquals(StepRisk.LOW, ConfirmationPolicy.risk(step, false))
        for (step in all) assertEquals(StepRisk.HIGH, ConfirmationPolicy.risk(step, true))
    }

    @Test
    fun everyStepAsksAlways() {
        for (step in all) for (sensitive in listOf(true, false)) {
            assertTrue(ConfirmationPolicy.mustAsk(ConfirmationLevel.EVERY_STEP, step, sensitive))
        }
    }

    @Test
    fun riskyOnlyAsksTapsTypingAndSubmits() {
        val level = ConfirmationLevel.RISKY_ONLY
        assertTrue(ConfirmationPolicy.mustAsk(level, tap, false))
        assertTrue(ConfirmationPolicy.mustAsk(level, type, false))
        assertTrue(ConfirmationPolicy.mustAsk(level, submit, false))
        assertFalse(ConfirmationPolicy.mustAsk(level, down, false))
        assertFalse(ConfirmationPolicy.mustAsk(level, up, false))
        assertFalse(ConfirmationPolicy.mustAsk(level, back, false))
    }

    @Test
    fun onePerPlanStillAsksTypingSubmitsAndLeavingTheApp() {
        val level = ConfirmationLevel.ONE_PER_PLAN
        assertFalse(ConfirmationPolicy.mustAsk(level, tap, false))
        assertFalse(ConfirmationPolicy.mustAsk(level, down, false))
        assertFalse(ConfirmationPolicy.mustAsk(level, up, false))
        assertTrue(ConfirmationPolicy.mustAsk(level, type, false))
        assertTrue(ConfirmationPolicy.mustAsk(level, submit, false))
        assertTrue(ConfirmationPolicy.mustAsk(level, back, false))
    }

    @Test
    fun sensitiveStepsAlwaysAskInEveryLevel() {
        for (level in ConfirmationLevel.entries) for (step in all) {
            assertTrue("$level $step", ConfirmationPolicy.mustAsk(level, step, sensitive = true))
            if (step.submit) assertTrue(ConfirmationPolicy.mustAsk(level, step, sensitive = false))
        }
    }

    @Test
    fun unknownStoredLevelFallsBackToEveryStep() {
        assertEquals(ConfirmationLevel.EVERY_STEP, ConfirmationPolicy.parse(null))
        assertEquals(ConfirmationLevel.EVERY_STEP, ConfirmationPolicy.parse("ALL_AUTO"))
        assertEquals(ConfirmationLevel.RISKY_ONLY, ConfirmationPolicy.parse("RISKY_ONLY"))
    }

    @Test
    fun summaryMatchesTheLevel() {
        val steps = listOf(tap, down)
        assertTrue(AppControlPlan.summary("App", steps).contains("cada paso"))
        assertTrue(AppControlPlan.summary("App", steps, ConfirmationLevel.RISKY_ONLY).contains("pulsar o escribir"))
        assertTrue(AppControlPlan.summary("App", steps, ConfirmationLevel.ONE_PER_PLAN).contains("delicados"))
    }

    private class Screen(var active: String? = PKG, var access: AppAccess = AppAccess.ALLOWED) : AppScreen {
        val done = mutableListOf<AppStep>()
        override fun activePackage(): String? = active
        override fun access(packageName: String?): AppAccess = access
        override suspend fun locate(step: AppStep): StepTarget? = StepTarget(step.target, "k-${step.target}")
        override suspend fun perform(step: AppStep, target: StepTarget?): Boolean {
            done += step
            return true
        }
    }

    private class Confirmer(private val onAsk: () -> Unit = {}) : StepConfirmer {
        val asked = mutableListOf<Pair<String, StepRisk>>()
        val told = mutableListOf<String>()
        override suspend fun ask(prompt: String, warning: String?): StepAnswer = error("se usa la versión con riesgo")
        override suspend fun ask(prompt: String, warning: String?, risk: StepRisk): StepAnswer {
            asked += prompt to risk
            onAsk()
            return StepAnswer.YES
        }
        override fun inform(text: String) { told += text }
        override fun close() {}
    }

    private fun run(level: ConfirmationLevel, steps: List<AppStep>, screen: Screen = Screen(), confirmer: Confirmer = Confirmer()): Triple<ActionResult, AppControlReport?, Confirmer> {
        var report: AppControlReport? = null
        val result = runBlocking {
            AppControlRunner(screen, confirmer, clock = { 0L }, waitMs = 0, settleMs = 0, level = level) { report = it }.run("App", PKG, steps)
        }
        return Triple(result, report, confirmer)
    }

    @Test
    fun riskyOnlySkipsScrollAndBackButAnnouncesThem() {
        val (result, report, confirmer) = run(ConfirmationLevel.RISKY_ONLY, listOf(down, tap, back))
        assertTrue(result.ok)
        assertEquals(1, confirmer.asked.size)
        assertEquals(StepRisk.MEDIUM, confirmer.asked.single().second)
        assertEquals(listOf("Bajo la pantalla en App.", "Vuelvo atrás en App."), confirmer.told)
        assertEquals(AppControlReport(ConfirmationLevel.RISKY_ONLY, 3, 3, 2, true), report)
    }

    @Test
    fun onePerPlanStillAsksSensitiveTap() {
        val (_, report, confirmer) = run(ConfirmationLevel.ONE_PER_PLAN, listOf(tap, AppStep(AppStepKind.TAP, target = "Enviar")))
        assertEquals(1, confirmer.asked.size)
        assertEquals(StepRisk.HIGH, confirmer.asked.single().second)
        assertEquals(1, report?.skipped)
    }

    @Test
    fun skippedStepsKeepTheAppChangeLimit() {
        val screen = Screen()
        val (result, report, _) = run(ConfirmationLevel.RISKY_ONLY, listOf(down, down), screen, Confirmer())
        assertTrue(result.ok)
        screen.active = "otra.app"
        val (stopped, second, _) = run(ConfirmationLevel.RISKY_ONLY, listOf(down), screen)
        assertFalse(stopped.ok)
        assertEquals(0, second?.done)
        assertEquals(2, report?.done)
    }

    @Test
    fun skippedStepsKeepTheBlockList() {
        val (result, _, confirmer) = run(ConfirmationLevel.ONE_PER_PLAN, listOf(down), Screen(access = AppAccess.BLOCKED))
        assertFalse(result.ok)
        assertTrue(confirmer.told.isEmpty())
    }

    @Test
    fun everyStepLevelBehavesAsBefore() {
        val (_, report, confirmer) = run(ConfirmationLevel.EVERY_STEP, listOf(down, up, back))
        assertEquals(3, confirmer.asked.size)
        assertEquals(0, report?.skipped)
    }

    private companion object {
        const val PKG = "com.example.app"
    }
}
