package com.dremarc.zafiro.ui

import com.dremarc.zafiro.data.messaging.MessageSender
import com.dremarc.zafiro.domain.messaging.MessageState
import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.repository.SettingsRepository
import com.dremarc.zafiro.ui.messaging.VoiceMessageViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class VoiceMessageViewModelTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sent = AtomicInteger()
    private val notices = CopyOnWriteArrayList<String>()

    private val settings = object : SettingsRepository {
        override val settings: StateFlow<AppSettings> =
            MutableStateFlow(AppSettings(telegramToken = "tok", telegramChatId = "123456"))
        override fun save(settings: AppSettings) = Unit
    }
    private val sender = object : MessageSender {
        override suspend fun send(recipientId: String, text: String): Result<Unit> {
            delay(20)
            sent.incrementAndGet()
            return Result.success(Unit)
        }
    }

    private fun vm() = VoiceMessageViewModel(sender, settings, undoMillis = 80, sendScope = scope, onOrphanResult = { notices += it })

    @After fun stop() = scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()

    private fun VoiceMessageViewModel.awaitSent() = runBlocking {
        repeat(100) { if (state.value == MessageState.Sent) return@runBlocking; delay(20) }
    }

    @Test fun learnsOnlyWhenTheUserEditsTheDictation() {
        val learned = CopyOnWriteArrayList<Pair<String, String>>()
        val v = VoiceMessageViewModel(sender, settings, undoMillis = 10_000, sendScope = scope, learn = { a, b -> learned += a to b })
        v.onListeningStarted()
        v.onFinalSpeech("dile a Mari que ya voy")
        assertTrue(learned.isEmpty())
        v.undo()
        v.onTextChange("dile a Marí que ya voy")
        v.submit()
        assertEquals(listOf("dile a Mari que ya voy" to "dile a Marí que ya voy"), learned.toList())
        v.undo()
        v.onTextChange("otra cosa escrita a mano")
        v.submit()
        assertEquals(1, learned.size)
    }

    @Test fun leavingDuringUndoStillSendsAndNotifies() {
        val v = vm()
        v.onTextChange("hola")
        v.submit()
        assertTrue(v.state.value is MessageState.PendingUndo)
        v.onCleared2()
        v.awaitSent()
        assertEquals(1, sent.get())
        assertEquals(1, notices.size)
    }

    @Test fun secondSubmitDoesNotRestartTimer() {
        val v = vm()
        v.onTextChange("hola")
        v.submit()
        runBlocking { delay(50) }
        v.submit()
        runBlocking { delay(60) }
        assertTrue(v.state.value is MessageState.Sending || v.state.value == MessageState.Sent)
        v.awaitSent()
        assertEquals(1, sent.get())
    }

    @Test fun undoWhileSendingDoesNotStickOrCancel() {
        val v = vm()
        v.onTextChange("hola")
        v.submit()
        runBlocking { delay(90) }
        v.undo()
        v.awaitSent()
        assertEquals(MessageState.Sent, v.state.value)
        assertEquals(1, sent.get())
    }

    @Test fun undoInsideWindowCancels() {
        val v = vm()
        v.onTextChange("hola")
        v.submit()
        v.undo()
        runBlocking { delay(200) }
        assertEquals(MessageState.Idle, v.state.value)
        assertEquals(0, sent.get())
    }

    private fun VoiceMessageViewModel.onCleared2() = release()
}
