package com.dremarc.zafiro.system

import android.app.Activity
import android.app.KeyguardManager
import android.app.StatusBarManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import com.dremarc.zafiro.R

/**
 * Paso 3 del plan JARVIS: abrir Zafiro rápido. Reúne el estado del asistente predeterminado,
 * el mosaico de Ajustes rápidos, el atajo del icono y el panel sobre la pantalla bloqueada.
 */
object QuickAccess {
    const val SHORTCUT_ID = "zafiro_voice"
    private const val PREFS = "quick_access"
    private const val KEY_TILE_ADDED = "tile_added"
    private const val ASSISTANT_SETTING = "voice_interaction_service"

    /** Qué hace el mosaico al tocarlo según el estado del bloqueo. */
    enum class TileLaunch { OPEN, UNLOCK_THEN_OPEN }

    /** Con bloqueo seguro (PIN, huella) primero se desbloquea; si no, se abre directo. */
    fun tileLaunch(isLocked: Boolean, isSecure: Boolean): TileLaunch =
        if (isLocked && isSecure) TileLaunch.UNLOCK_THEN_OPEN else TileLaunch.OPEN

    /** Verdadero si el ajuste `voice_interaction_service` apunta a nuestro servicio. */
    fun isOwnAssistant(settingValue: String?, packageName: String): Boolean {
        val component = settingValue?.trim().orEmpty()
        if (component.isEmpty()) return false
        val parsed = ComponentNameParts.parse(component) ?: return false
        return parsed.first.equals(packageName, ignoreCase = true) &&
            parsed.second.equals(ZafiroVoiceInteractionService::class.java.name, ignoreCase = true)
    }

    /** Android 13+ deja pedir que se añada el mosaico con una ventana del sistema. */
    fun canAskToAddTile(sdk: Int = Build.VERSION.SDK_INT): Boolean = sdk >= 33

    /**
     * ¿Zafiro es el asistente del sistema? En Android 10+ se pregunta al gestor de roles;
     * si no responde (algunas capas como HyperOS), se mira el ajuste seguro.
     */
    fun isAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val held = runCatching {
                val roles = context.getSystemService(RoleManager::class.java)
                roles != null && roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }.getOrDefault(false)
            if (held) return true
        }
        val value = runCatching { Settings.Secure.getString(context.contentResolver, ASSISTANT_SETTING) }.getOrNull()
        return isOwnAssistant(value, context.packageName)
    }

    fun isTileAdded(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_TILE_ADDED, false)

    internal fun setTileAdded(context: Context, added: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_TILE_ADDED, added).apply()
    }

    /**
     * Pide al sistema añadir el mosaico (Android 13+). [onResult] recibe true si quedó puesto.
     * En versiones anteriores devuelve false sin hacer nada: hay que añadirlo a mano.
     */
    fun askToAddTile(context: Context, label: String, onResult: (Boolean) -> Unit): Boolean {
        if (!canAskToAddTile()) return false
        val statusBar = context.getSystemService(StatusBarManager::class.java) ?: return false
        return runCatching {
            statusBar.requestAddTileService(
                ComponentName(context, ZafiroTileService::class.java),
                label,
                Icon.createWithResource(context, R.drawable.ic_z_mic),
                context.mainExecutor,
            ) { result ->
                val added = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                if (added) setTileAdded(context, true)
                onResult(added)
            }
            true
        }.getOrDefault(false)
    }

    /** Atajo "Hablar" al mantener pulsado el icono de la app. Si falla, la app sigue igual. */
    fun publishShortcut(context: Context, label: String) {
        runCatching {
            val manager = context.getSystemService(ShortcutManager::class.java) ?: return
            val intent = AssistantEntry.openVoiceIntent(context).setAction(Intent.ACTION_VIEW)
            val shortcut = ShortcutInfo.Builder(context, SHORTCUT_ID)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(Icon.createWithResource(context, R.drawable.ic_z_mic))
                .setIntent(intent)
                .build()
            manager.dynamicShortcuts = listOf(shortcut)
        }
    }

    /**
     * Deja ver el panel sobre la pantalla bloqueada y enciende la pantalla.
     */
    fun showOverLockScreen(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity.setShowWhenLocked(true)
            activity.setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    /**
     * Pide desbloquear. Solo [onUnlocked] deja usar el asistente; si la persona cancela o falla,
     * la pantalla se cierra.
     */
    fun requestUnlock(activity: Activity, onUnlocked: () -> Unit) {
        val keyguard = activity.getSystemService(KeyguardManager::class.java) ?: return
        if (!keyguard.isKeyguardLocked) return onUnlocked()
        keyguard.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = onUnlocked()
            override fun onDismissCancelled() = activity.finish()
            override fun onDismissError() = activity.finish()
        })
    }
}

/** "paquete/clase" o "paquete/.Clase" → (paquete, clase completa). Sin dependencias de Android para probarlo. */
internal object ComponentNameParts {
    fun parse(value: String): Pair<String, String>? {
        val slash = value.indexOf('/')
        if (slash <= 0 || slash == value.length - 1) return null
        val pkg = value.substring(0, slash)
        val cls = value.substring(slash + 1)
        return pkg to if (cls.startsWith(".")) pkg + cls else cls
    }
}
