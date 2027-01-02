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
        var found: (AppStep) -> StepTarget? = { StepTarget(it.target, "nodo-${it.target}") },
    ) : AppScreen {
        val done = mutableListOf<AppStep>()
        override fun activePackage(): String? = active
        override fun access(packageName: String?): AppAccess = access
        val targets = mutableListOf<StepTarget?>()
        override suspend fun locate(step: AppStep): StepTarget? = found(step)
        override suspend fun perform(step: AppStep, target: StepTarget?): Boolean {
            targets += target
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

    @Test
    fun choosesExactLabelIgnoringCaseAndAccents() {
        val nodes = listOf(NodeLabel("Buscar en historial", "", "a"), NodeLabel("BÚSQUEDA", "", "b"), NodeLabel("Buscar", "", "c"))
        assertEquals("c", TapMatcher.choose("buscar", nodes)?.key)
        assertEquals("b", TapMatcher.choose("busqueda", nodes)?.key)
        assertEquals("d", TapMatcher.choose("Enviar", listOf(NodeLabel("", "enviar", "d")))?.key)
    }

    @Test
    fun partialMatchNeedsWholeWordsAndShowsTheRealLabel() {
        val nodes = listOf(NodeLabel("Enviar dinero", "", "a"), NodeLabel("Token", "", "b"))
        assertEquals("Enviar dinero", TapMatcher.choose("enviar", nodes)?.label)
        // «ok» está dentro de «Token», pero no es una palabra.
        assertNull(TapMatcher.choose("ok", nodes))
        assertNull(TapMatcher.choose("envi", nodes))
    }

    @Test
    fun twoDifferentPartialMatchesAreNotGuessed() {
        val nodes = listOf(NodeLabel("Eliminar chat", "", "a"), NodeLabel("Eliminar cuenta", "", "b"))
        assertNull(TapMatcher.choose("Eliminar", nodes))
    }

    @Test
    fun warningLooksAtTheRealLabel() {
        val step = AppStep(AppStepKind.TAP, target = "Siguiente")
        for (label in listOf("Confirmar", "Aceptar", "OK", "Pagar ahora")) {
            assertNotNull(label, AppControlPlan.warning(step, StepTarget(label, "k")))
        }
        assertNotNull(AppControlPlan.warning(step, StepTarget("Siguiente", "k", other = "Comprar")))
        assertNull(AppControlPlan.warning(step, StepTarget("Siguiente", "k")))
    }

    @Test
    fun theCardNamesTheRealButtonAndTheTargetField() {
        val tap = AppControlPlan.describe(AppStep(AppStepKind.TAP, "Enviar"), "App", StepTarget("Enviar dinero", "k"))
        assertEquals("Voy a pulsar «Enviar dinero» en App. ¿Sí?", tap)
        val type = AppStep(AppStepKind.TYPE, text = "hola")
        assertEquals("Voy a escribir «hola» en el campo «Mensaje» de App. ¿Sí?", AppControlPlan.describe(type, "App", StepTarget("Mensaje", "k")))
        assertEquals("Voy a escribir «hola» en un campo sin nombre de App. ¿Sí?", AppControlPlan.describe(type, "App", StepTarget("", "k")))
    }

    @Test
    fun theConfirmedNodeIsTheOneTouched() = runBlocking {
        val screen = FakeScreen(found = { StepTarget("Real", "nodo-7") })
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES))
        runner(screen, confirmer).run("App", PKG, listOf(AppStep(AppStepKind.TAP, "rea")))
        assertEquals("nodo-7", screen.targets.single()?.key)
        assertTrue(confirmer.prompts.single().contains("«Real»"))
    }

    @Test
    fun neverTypesIntoAPasswordField() = runBlocking {
        val screen = FakeScreen(found = { StepTarget("Clave", "k", password = true) })
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES))
        val result = runner(screen, confirmer).run("App", PKG, listOf(AppStep(AppStepKind.TYPE, text = "1234")))
        assertFalse(result.ok)
        assertTrue(screen.done.isEmpty())
        assertTrue(confirmer.prompts.isEmpty())
    }

    @Test
    fun missingTargetIsNotAsked() = runBlocking {
        val screen = FakeScreen(found = { null })
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES))
        assertFalse(runner(screen, confirmer).run("App", PKG, listOf(AppStep(AppStepKind.TAP, "Nada"))).ok)
        assertTrue(confirmer.prompts.isEmpty())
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
    fun sensitiveAppIsRefusedPlainlyAndNeverTouched() = runBlocking {
        val screen = FakeScreen(access = AppAccess.SENSITIVE)
        val confirmer = FakeConfirmer(listOf(StepAnswer.YES, StepAnswer.YES))
        val result = runner(screen, confirmer).run("Mi Banco", PKG, plan)
        assertFalse(result.ok)
        assertEquals("Zafiro no toca esa app (Mi Banco). Es una app sensible.", result.message)
        assertTrue(screen.done.isEmpty())
        assertTrue(confirmer.prompts.isEmpty())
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

    @Test
    fun synonymsFindTheButtonInAnotherLanguage() {
        val nodes = listOf(NodeLabel("Search", "", "s"), NodeLabel("Library", "", "l"))
        assertEquals("s", TapMatcher.choose("Buscar", nodes)?.key)
        assertEquals("Search", TapMatcher.choose("búsqueda", nodes)?.label)
        assertEquals("l", TapMatcher.choose("biblioteca", nodes)?.key)
        assertEquals("s", TapMatcher.choose("RECHERCHER", nodes)?.key)
        // Solo para una palabra suelta y sin adivinar entre dos.
        assertNull(TapMatcher.choose("buscar canciones", nodes))
        assertNull(TapMatcher.choose("buscar", listOf(NodeLabel("Search people", "", "a"), NodeLabel("Search places", "", "b"))))
    }

    @Test
    fun anExactNameWinsOverASynonym() {
        val nodes = listOf(NodeLabel("Search", "", "en"), NodeLabel("Buscar", "", "es"))
        assertEquals("es", TapMatcher.choose("buscar", nodes)?.key)
    }

    @Test
    fun synonymMatchStillWarnsOnTheRealLabel() {
        val target = TapMatcher.choose("compartir", listOf(NodeLabel("Share", "", "k")))!!
        assertEquals("Share", target.label)
        assertNotNull(AppControlPlan.warning(AppStep(AppStepKind.TAP, "compartir"), target))
    }

    @Test
    fun noAnswerSaysSoAndDoesNothing() = runBlocking {
        val screen = FakeScreen()
        val confirmer = FakeConfirmer(listOf(StepAnswer.TIMEOUT))
        val result = runner(screen, confirmer).run("YouTube", PKG, plan)
        assertTrue(screen.done.isEmpty())
        assertTrue(result.message.startsWith("No respondiste a tiempo"))
        assertTrue(confirmer.closed)
    }

    @Test
    fun aFailedTapIsRetriedOnceOnTheSameNode() = runBlocking {
        var failures = 1
        val screen = object : AppScreen {
            val done = mutableListOf<AppStep>()
            override fun activePackage(): String? = PKG
            override fun access(packageName: String?) = AppAccess.ALLOWED
            override suspend fun locate(step: AppStep) = StepTarget(step.target, "nodo")
            override suspend fun perform(step: AppStep, target: StepTarget?): Boolean {
                if (failures-- > 0) return false
                done += step
                return true
            }
        }
        val step = AppStep(AppStepKind.TAP, "Buscar")
        val result = runner(screen, FakeConfirmer(listOf(StepAnswer.YES))).run("YouTube", PKG, listOf(step))
        assertTrue(result.ok)
        assertEquals(listOf(step), screen.done)
    }

    @Test
    fun noRetryWhenTheConfirmedNodeChanged() = runBlocking {
        var calls = 0
        val screen = object : AppScreen {
            var performed = 0
            override fun activePackage(): String? = PKG
            override fun access(packageName: String?) = AppAccess.ALLOWED
            override suspend fun locate(step: AppStep) = StepTarget(step.target, "nodo-${calls++}")
            override suspend fun perform(step: AppStep, target: StepTarget?): Boolean {
                performed++
                return false
            }
        }
        val result = runner(screen, FakeConfirmer(listOf(StepAnswer.YES))).run("YouTube", PKG, listOf(AppStep(AppStepKind.TAP, "Buscar")))
        assertFalse(result.ok)
        assertEquals(1, screen.performed)
    }
}
