package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad de Zafiro. Solo expone su estado a [SystemBridge]: no procesa,
 * registra ni guarda el contenido de los eventos. No se puede probar con tests unitarios.
 */
class ZafiroAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        SystemBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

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
