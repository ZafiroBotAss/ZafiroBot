package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad de Zafiro. Expone su estado a [SystemBridge] y le pasa en memoria
 * paquete, clase y título de la ventana activa para la política de acciones de pantalla; no
 * registra ni guarda nada. No se puede probar con tests unitarios.
 */
class ZafiroAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        SystemBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // La tarjeta flotante propia no cambia la pantalla que hay debajo.
        if (event.packageName?.toString() == packageName && event.className?.startsWith("android.") == true) return
        SystemBridge.onWindowChanged(
            event.packageName?.toString(),
            event.className?.toString(),
            event.text?.firstOrNull()?.toString(),
        )
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        SystemBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        SystemBridge.detach(this)
        super.onDestroy()
    }
}
