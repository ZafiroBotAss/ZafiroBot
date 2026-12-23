package com.dremarc.zafiro.data.localai

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import com.dremarc.zafiro.i18n.tr
import com.dremarc.zafiro.system.FreeRamPrompt
import kotlinx.coroutines.delay

object ProtectedApps {
    fun of(context: Context, packages: Collection<String>): Set<String> {
        val pm = context.packageManager
        val found = mutableSetOf(context.packageName)
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { found += it }
        runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let { found += it }
        listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(AlarmClock.ACTION_SET_ALARM),
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(AlarmClock.ACTION_SET_TIMER),
        ).forEach { intent ->
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL).forEach { found += it.activityInfo.packageName }
        }
        context.getSystemService(InputMethodManager::class.java)?.inputMethodList?.forEach { found += it.packageName }
        context.getSystemService(AccessibilityManager::class.java)
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            ?.forEach { found += it.resolveInfo.serviceInfo.packageName }
        val system = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        packages.forEach {
            val info = runCatching { pm.getApplicationInfo(it, 0) }.getOrNull()
            if (info == null || info.flags and system != 0) found += it
        }
        return found
    }
}

object RamFreer {
    suspend fun free(context: Context, spec: LocalModelSpec, closable: Set<String>, never: Set<String>) {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory) ?: return
        if (!RamSelection.needsMemory(memory.availMem, spec.ramNeeded)) return
        if (closable.isEmpty()) {
            say(context, tr("Hay poca memoria libre para la IA del teléfono. En Ajustes puedes elegir apps que se pueden cerrar."))
            return
        }
        if (!ShizukuCleaner.granted()) {
            say(context, tr("Hay poca memoria libre, pero Shizuku no está disponible o no tiene permiso: no cierro ninguna app."))
            return
        }
        val done = ShizukuCleaner.use(context) { shell ->
            val wanted = candidates(context, shell, closable, never)
            if (wanted.isEmpty()) return@use
            val pm = context.packageManager
            val labels = wanted.map { name ->
                runCatching { pm.getApplicationLabel(pm.getApplicationInfo(name, 0)).toString() }.getOrDefault(name)
            }
            if (!FreeRamPrompt.ask(context, labels)) {
                say(context, tr("No cerré ninguna app."))
                return@use
            }
            val still = candidates(context, shell, wanted.toSet(), never)
            val failed = still.count { !shell.forceStop(it) }
            if (failed > 0) say(context, tr("No pude cerrar {0} apps.", failed))
            delay(1000)
        }
        if (done == null) say(context, tr("No pude conectar con Shizuku: no cierro ninguna app."))
    }

    private fun candidates(context: Context, shell: ShizukuShell, closable: Set<String>, never: Set<String>): List<String> {
        val running = ShellOutput.running(shell.processes() ?: return emptyList())
        val foreground = shell.activities()?.let { ShellOutput.foreground(it, context.packageName) }
        val uids = shell.audio()?.let { ShellOutput.audioUids(it) }
        val playing = context.getSystemService(AudioManager::class.java)?.isMusicActive ?: true
        val audio = uids?.takeUnless { playing && it.isEmpty() }
            ?.flatMap { context.packageManager.getPackagesForUid(it)?.toList().orEmpty() }
            ?.toSet()
        return RamSelection.select(
            closable,
            never,
            ProtectedApps.of(context, closable),
            PhoneState(running, foreground, audio),
        )
    }

    private fun say(context: Context, text: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }
}
