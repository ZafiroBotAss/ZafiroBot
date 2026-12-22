package com.dremarc.zafiro.voice

import com.dremarc.zafiro.system.AppAccess
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppControlTest {

    private fun steps(json: String): JsonArray = Json.parseToJsonElement(json).jsonArray

    @Test
    fun parsesTheFourKindsOfStep() {
        val parsed = AppControlPlan.parseSteps(
            steps(
                """[{"do":"tap","target":" Buscar "},{"do":"type","text":"recetas de arroz","submit":true},""" +
                    """{"do":"scroll","direction":"up"},{"do":"scroll"},{"do":"back"}]""",
            ),
        )
        assertEquals(
            listOf(
                AppStep(AppStepKind.TAP, target = "Buscar"),
                AppStep(AppStepKind.TYPE, text = "recetas de arroz", submit = true),
                AppStep(AppStepKind.SCROLL_UP),
                AppStep(AppStepKind.SCROLL_DOWN),
                AppStep(AppStepKind.BACK),
            ),
            parsed,
        )
    }

    @Test
    fun oneBrokenStepCancelsThePlan() {
        assertNull(AppControlPlan.parseSteps(steps("""[{"do":"tap","target":"Buscar"},{"do":"swipe","x":10}]""")))
        assertNull(AppControlPlan.parseSteps(steps("""[{"do":"tap","target":""}]""")))
        assertNull(AppControlPlan.parseSteps(steps("""[{"do":"type","text":""}]""")))
        assertNull(AppControlPlan.parseSteps(steps("""[{"do":"scroll","direction":"left"}]""")))
        assertNull(AppControlPlan.parseSteps(steps("""["tap"]""")))
        assertNull(AppControlPlan.parseSteps(steps("[]")))
        assertNull(AppControlPlan.parseSteps(null))
        val tooMany = (1..AppControlPlan.MAX_STEPS + 1).joinToString(",", "[", "]") { """{"do":"back"}""" }
        assertNull(AppControlPlan.parseSteps(steps(tooMany)))
        val longText = "a".repeat(AppControlPlan.MAX_TEXT + 1)
        assertNull(AppControlPlan.parseSteps(steps("""[{"do":"type","text":"$longText"}]""")))
    }

    @Test
    fun aiActionBecomesAppControlThatNeedsConfirmation() {
        val command = AiActionParser.parse(
            """{"action":"app_control","args":{"app":"YouTube","steps":[{"do":"tap","target":"Buscar"},{"do":"type","text":"gatos","submit":true}]}}""",
        )
        assertTrue(command is VoiceCommand.AppControl)
        command as VoiceCommand.AppControl
        assertEquals("YouTube", command.app)
        assertEquals(2, command.steps.size)
        assertTrue(command.requiresConfirmation())
        assertTrue(command.speaksPrivateText())
        assertNull(AiActionParser.parse("""{"action":"app_control","args":{"app":"","steps":[{"do":"back"}]}}"""))
        assertNull(AiActionParser.parse("""{"action":"app_control","args":{"app":"YouTube"}}"""))
    }

    @Test
    fun modsCannotUseAppControl() {
        assertFalse(AiActionParser.APP_CONTROL in AiActionParser.ACTIONS)
        assertTrue("app_control" in AiActionParser.SYSTEM_PROMPT)
    }

    @Test
    fun gateNeverExecutesAppControlWithoutConfirm() {
        val gate = ConfirmationGate()
        val command = VoiceCommand.AppControl("YouTube", listOf(AppStep(AppStepKind.BACK)))
        assertTrue(gate.submit(command) is GateOutcome.AskConfirmation)
        assertFalse(GateOutcome.Execute(command).isAllowed())
        assertTrue((gate.confirm() as GateOutcome.Execute).isAllowed())
    }

    @Test
    fun describesEachStepAndWarnsOnSensitiveOnes() {
        assertEquals("Voy a pulsar «Buscar» en YouTube. ¿Sí?", AppControlPlan.describe(AppStep(AppStepKind.TAP, "Buscar"), "YouTube"))
        assertTrue(AppControlPlan.describe(AppStep(AppStepKind.TYPE, text = "hola", submit = true), "YouTube").contains("Intro"))
        assertNull(AppControlPlan.warning(AppStep(AppStepKind.TAP, "Buscar")))
        assertNotNull(AppControlPlan.warning(AppStep(AppStepKind.TAP, "Enviar")))
        assertNotNull(AppControlPlan.warning(AppStep(AppStepKind.TAP, "Comprar ahora")))
        assertNotNull(AppControlPlan.warning(AppStep(AppStepKind.TYPE, text = "hola", submit = true)))
        assertNull(AppControlPlan.warning(AppStep(AppStepKind.BACK)))
    }

    private class FakeScreen(
        var active: String? = PKG,
        var access: AppAccess = AppAccess.ALLOWED,
        val failOn: Int = -1,
    ) : AppScreen {
        val done = mutableListOf<AppStep>()
        override fun activePackage(): String? = active
        override fun access(packageName: String?): AppAccess = access
        override suspend fun perform(step: AppStep): Boolean {
            if (done.size == failOn) return false
            done += step
            return true
        }
    }

    private class FakeConfirmer(private val answers: List<StepAnswer>, val onAsk: () -> Unit = {}) : StepConfirmer {
        val prompts = mutableListOf<String>()
        var closed = false
        override suspend fun ask(prompt: String, warning: String?): StepAnswer {
            prompts += prompt
            onAsk()
            return answers.getOrElse(prompts.size - 1) { StepAnswer.STOP }
        }
        override fun close() { closed = true }
    }

    private val plan = listOf(
        AppStep(AppStepKind.TAP, target = "Buscar"),
        AppStep(AppStepKind.TYPE, text = "gatos", submit = true),
    )

    private fun runner(screen: AppScreen, confirmer: StepConfirmer, clock: () -> Long = { 0L }) =
        AppControlRunner(screen, confirmer, clock = clock, waitMs = 0, settleMs = 0)

    @Test
    fun everyStepIsAskedBeforeItIsDone() = runBlocking {
        val screen = FakeScreen()
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.YES))
        val result = runner(screen, confirmer).run("YouTube", PKG, plan)
        assertTrue(result.ok)
        assertEquals(plan, screen.done)
        assertEquals(2, confirmer.prompts.size)
        assertTrue(confirmer.closed)
    }

    @Test
    fun stopDoesNothingMore() = runBlocking {
        val screen = FakeScreen()
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.STOP))
        val result = runner(screen, confirmer).run("YouTube", PKG, plan)
        assertEquals(listOf(plan[0]), screen.done)
        assertTrue(result.message.startsWith("Me detengo."))
        assertTrue(confirmer.closed)
    }

    @Test
    fun notAllowedOrBlockedAppIsNeverTouched() = runBlocking {
        for (access in listOf(AppAccess.NOT_IN_LIST, AppAccess.BLOCKED, AppAccess.NO_APP)) {
            val screen = FakeScreen(access = access)
            val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.YES))
            val result = runner(screen, confirmer).run("YouTube", PKG, plan)
            assertFalse(result.ok)
            assertTrue(screen.done.isEmpty())
            assertTrue(confirmer.prompts.isEmpty())
        }
    }

    @Test
    fun switchingAppWhileAskingStops() = runBlocking {
        val screen = FakeScreen()
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.YES)) { screen.active = "com.other.app" }
        val result = runner(screen, confirmer).run("YouTube", PKG, plan)
        assertFalse(result.ok)
        assertTrue(screen.done.isEmpty())
    }

    @Test
    fun appThatNeverOpensStops() = runBlocking {
        val screen = FakeScreen(active = "com.launcher")
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES))
        val result = runner(screen, confirmer).run("YouTube", PKG, plan)
        assertFalse(result.ok)
        assertTrue(confirmer.prompts.isEmpty())
    }

    @Test
    fun failedStepStopsTheRest() = runBlocking {
        val screen = FakeScreen(failOn = 0)
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.YES))
        val result = runner(screen, confirmer).run("YouTube", PKG, plan)
        assertFalse(result.ok)
        assertTrue(result.message.contains("Buscar"))
        assertEquals(1, confirmer.prompts.size)
    }

    @Test
    fun timeLimitStops() = runBlocking {
        var now = 0L
        val screen = FakeScreen()
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.YES)) { now += AppControlPlan.TIME_LIMIT_MS + 1 }
        val result = runner(screen, confirmer, clock = { now }).run("YouTube", PKG, plan)
        assertFalse(result.ok)
        assertTrue(screen.done.isEmpty())
    }

    @Test
    fun emptyOrHugePlanDoesNothing() = runBlocking {
        val screen = FakeScreen()
        val confirmer = FakeConfirmer(emptyList())
        assertFalse(runner(screen, confirmer).run("YouTube", PKG, emptyList()).ok)
        val huge = List(AppControlPlan.MAX_STEPS + 1) { AppStep(AppStepKind.BACK) }
        assertFalse(runner(screen, confirmer).run("YouTube", PKG, huge).ok)
        assertTrue(confirmer.prompts.isEmpty())
    }

    private companion object {
        const val PKG = "com.google.android.youtube"
    }
}
