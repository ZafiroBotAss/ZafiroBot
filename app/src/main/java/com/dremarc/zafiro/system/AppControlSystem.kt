package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.dremarc.zafiro.i18n.I18n
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.agent.ActionRisk
import com.dremarc.zafiro.agent.AuditEntry
import com.dremarc.zafiro.agent.AuditEvent
import com.dremarc.zafiro.agent.ConnectionLevel
import com.dremarc.zafiro.agent.FileAuditLog
import com.dremarc.zafiro.agent.RunMode
import com.dremarc.zafiro.voice.ActionResult
import com.dremarc.zafiro.voice.AppControlReport
import com.dremarc.zafiro.voice.ConfirmationPolicy
import com.dremarc.zafiro.voice.StepRisk
import com.dremarc.zafiro.voice.AppControlRunner
import com.dremarc.zafiro.voice.AppScreen
import com.dremarc.zafiro.voice.AppStep
import com.dremarc.zafiro.voice.AppStepKind
import com.dremarc.zafiro.voice.StepAnswer
import com.dremarc.zafiro.voice.StepConfirmer
import com.dremarc.zafiro.voice.StepTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/** Punto de entrada del control de apps en el teléfono. No se puede probar con tests unitarios. */
object SystemAppControl {
    suspend fun run(context: Context, app: String, packageName: String, steps: List<AppStep>): ActionResult {
        val service = SystemBridge.overlayService()
            ?: return ActionResult(false, tr("Activa la accesibilidad de Zafiro para controlar apps."))
        val store = AllowedAppsStore.get(context)
        val audit = FileAuditLog(File(context.filesDir, "agent/audit.jsonl"))
        return AppControlRunner(BridgeAppScreen(store), AppControlOverlay(service), level = store.level) { report ->
            runCatching { audit.append(auditEntry(packageName, report)) }
        }.run(app, packageName, steps)
    }

    /** Solo paquete, nivel y cuentas: nada de lo que había en pantalla. */
    internal fun auditEntry(packageName: String, report: AppControlReport, now: Long = System.currentTimeMillis()) = AuditEntry(
        timestamp = now,
        event = if (report.ok) AuditEvent.EXECUTED else AuditEvent.INTERRUPTED,
        action = "app_control",
        fingerprint = packageName,
        risk = ActionRisk.WRITE_INTERNAL,
        level = ConnectionLevel.SAFE,
        mode = RunMode.GATED,
        detail = "nivel=${report.level.name} pasos=${report.done}/${report.total} sin_preguntar=${report.skipped}",
    )
}

/** Pasos hechos con el servicio de accesibilidad, solo si la app sigue permitida. */
private class BridgeAppScreen(private val store: AllowedAppsStore) : AppScreen {
    override fun activePackage(): String? = SystemBridge.activePackage()

    override fun access(packageName: String?): AppAccess {
        val listed = store.access(packageName)
        // La política general también mira la ventana (por ejemplo, la pantalla de seguridad de Ajustes).
        // Con un campo de contraseña a la vista (inicio de sesión, banca dentro de otra app) tampoco.
        return if (listed == AppAccess.ALLOWED &&
            (!SystemBridge.isScreenActionAllowed(packageName) || SystemBridge.hasPasswordField())
        ) {
            AppAccess.BLOCKED
        } else {
            listed
        }
    }

    override suspend fun locate(step: AppStep): StepTarget? = withContext(Dispatchers.Main) {
        when (step.kind) {
            AppStepKind.TAP -> SystemBridge.findTapTarget(step.target)
            AppStepKind.TYPE -> SystemBridge.findInputTarget()
            else -> null
        }
    }

    override suspend fun perform(step: AppStep, target: StepTarget?): Boolean = withContext(Dispatchers.Main) {
        when (step.kind) {
            AppStepKind.TAP -> target != null && SystemBridge.clickTarget(target)
            AppStepKind.TYPE -> target != null && SystemBridge.typeText(step.text, submit = step.submit, only = target.key)
            AppStepKind.SCROLL_DOWN -> SystemBridge.scroll(forward = true)
            AppStepKind.SCROLL_UP -> SystemBridge.scroll(forward = false)
            AppStepKind.BACK -> SystemBridge.back()
        }
    }
}

/**
 * Tarjeta flotante sobre la app controlada, con la voz del teléfono. Usa la capa de accesibilidad,
 * así que no pide el permiso de "mostrar sobre otras apps". Si no hay respuesta en 30 s, para.
 */
private class AppControlOverlay(private val service: AccessibilityService) : StepConfirmer {
    private val main = Handler(Looper.getMainLooper())
    private val windows = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null

    override suspend fun ask(prompt: String, warning: String?): StepAnswer = ask(prompt, warning, StepRisk.MEDIUM)

    override suspend fun ask(prompt: String, warning: String?, risk: StepRisk): StepAnswer = withContext(Dispatchers.Main) {
        speak(listOfNotNull(prompt, warning).joinToString(" "))
        val answer = withTimeoutOrNull(ANSWER_TIMEOUT_MS) {
            suspendCancellableCoroutine<StepAnswer> { cont ->
                show(prompt, warning, risk) { choice ->
                    hide()
                    if (cont.isActive) cont.resume(choice)
                }
                cont.invokeOnCancellation { main.post { hide() } }
            }
        }
        hide()
        answer ?: StepAnswer.TIMEOUT
    }

    override fun inform(text: String) {
        main.post { speak(text) }
    }

    override fun close() {
        main.post {
            hide()
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }

    private fun speak(text: String) {
        if (tts == null) {
            tts = TextToSpeech(service) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) pendingSpeech?.let { say(it) }
                pendingSpeech = null
            }
        }
        if (ttsReady) say(text) else pendingSpeech = text
    }

    private fun say(text: String) {
        val engine = tts ?: return
        runCatching { engine.setLanguage(Locale.forLanguageTag(I18n.language)) }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE)
    }

    private fun show(prompt: String, warning: String?, risk: StepRisk, onAnswer: (StepAnswer) -> Unit) {
        hide()
        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(CARD)
            }
            elevation = dp(8).toFloat()
        }
        card.addView(label("Zafiro · " + ConfirmationPolicy.label(risk), 13f, if (risk == StepRisk.HIGH) WARNING else MUTED, bold = true))
        card.addView(label(prompt, 17f, Color.WHITE).apply { setPadding(0, dp(6), 0, 0) })
        if (warning != null) card.addView(label(warning, 14f, WARNING).apply { setPadding(0, dp(8), 0, 0) })
        val row = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(12), 0, 0)
        }
        row.addView(button(tr("Parar"), STOP_COLOR) { onAnswer(StepAnswer.STOP) })
        row.addView(button(tr("Sí, hazlo"), YES_COLOR) { onAnswer(StepAnswer.YES) }.apply {
            (layoutParams as LinearLayout.LayoutParams).marginStart = dp(10)
        })
        card.addView(row)
        val frame = FrameLayout(service).apply {
            setPadding(dp(14), 0, dp(14), dp(28))
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM }
        val added = runCatching { windows.addView(frame, params) }.isSuccess
        if (added) view = frame else onAnswer(StepAnswer.STOP)
    }

    private fun hide() {
        val current = view ?: return
        view = null
        runCatching { windows.removeView(current) }
    }

    private fun label(text: String, sp: Float, color: Int, bold: Boolean = false) = TextView(service).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun button(text: String, color: Int, onClick: () -> Unit) = Button(service).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.WHITE)
        minHeight = dp(48)
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(color)
        }
        setPadding(dp(18), 0, dp(18), 0)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setOnClickListener { onClick() }
    }

    private fun dp(value: Int): Int = (value * service.resources.displayMetrics.density).toInt()

    private companion object {
        const val ANSWER_TIMEOUT_MS = 30_000L
        const val UTTERANCE = "zafiro-app-control"
        const val CARD = 0xF21F1B18.toInt()
        const val MUTED = 0xFFB9AFA5.toInt()
        const val WARNING = 0xFFF2B866.toInt()
        const val YES_COLOR = 0xFF3E7C5A.toInt()
        const val STOP_COLOR = 0xFF8C3B32.toInt()
    }
}
