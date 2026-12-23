package com.dremarc.zafiro.system

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

object FreeRamPrompt {
    private const val TIMEOUT_MS = 30_000L

    @Volatile var labels: List<String> = emptyList()
        private set
    @Volatile var answer: CompletableDeferred<Boolean>? = null
        private set

    suspend fun ask(context: Context, apps: List<String>): Boolean = withContext(Dispatchers.Main) {
        if (apps.isEmpty() || answer != null) return@withContext false
        val pending = CompletableDeferred<Boolean>()
        labels = apps
        answer = pending
        try {
            val intent = Intent(context, FreeRamActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isFailure) return@withContext false
            withTimeoutOrNull(TIMEOUT_MS) { pending.await() } ?: false
        } finally {
            pending.complete(false)
            answer = null
            labels = emptyList()
        }
    }
}

class FreeRamActivity : Activity() {
    private var pending: CompletableDeferred<Boolean>? = null
    private var dialog: AlertDialog? = null
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = FreeRamPrompt.answer
        val apps = FreeRamPrompt.labels
        if (request == null || request.isCompleted || apps.isEmpty()) {
            finish()
            return
        }
        pending = request
        val title = tr("¿Cierro estas apps para liberar memoria?")
        val shown = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setMessage(apps.joinToString("\n") { "• $it" })
            .setPositiveButton(tr("Sí, ciérralas")) { _, _ -> reply(true) }
            .setNegativeButton(tr("No")) { _, _ -> reply(false) }
            .setOnCancelListener { reply(false) }
            .create()
        shown.setCanceledOnTouchOutside(false)
        shown.show()
        shown.getButton(AlertDialog.BUTTON_POSITIVE).filterTouchesWhenObscured = true
        dialog = shown
        request.invokeOnCompletion { runOnUiThread { finish() } }
        tts = TextToSpeech(applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.setLanguage(Locale.forLanguageTag(I18n.language))
                tts?.speak("$title ${apps.joinToString(", ")}", TextToSpeech.QUEUE_FLUSH, null, "free-ram")
            }
        }
    }

    private fun reply(yes: Boolean) {
        pending?.complete(yes)
        finish()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) pending?.complete(false)
    }

    override fun onDestroy() {
        dialog?.dismiss()
        tts?.shutdown()
        if (!isChangingConfigurations) pending?.complete(false)
        super.onDestroy()
    }
}
