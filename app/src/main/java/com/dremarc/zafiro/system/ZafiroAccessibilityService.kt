package com.dremarc.zafiro.system

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Servicio de accesibilidad de Zafiro. Expone su estado a [SystemBridge] y le pasa en memoria
 * paquete, clase y título de la ventana activa para la política de acciones de pantalla; no
 * registra ni guarda nada. Con una app de la lista de apps sensibles delante no lee nada de la ventana
 * (solo el nombre del paquete) y el puente se niega a leer o tocar la pantalla. No se puede probar con tests unitarios.
 */
class ZafiroAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        SystemBridge.attach(this)
        // Si la app del primer plano ya es sensible al conectar no hay evento que lo diga: el puente mira
        // solo el nombre de su paquete (nada más de la ventana) para empezar bloqueado.
        SystemBridge.syncForegroundOnConnect()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // MODO DE APPS SENSIBLES: esto va PRIMERO y usa SOLO event.packageName (ni clase, ni texto, ni tipo,
        // ni la ventana). Si la app está en la lista se avisa al puente y se sale sin leer nada más.
        // La configuración solo recibe typeWindowStateChanged, y AccessibilityServiceInfo.packageNames
        // únicamente puede INCLUIR paquetes (no excluir), así que el servicio sigue viendo los eventos de
        // ventana de todas las apps y el filtro tiene que ser este, antes de cualquier otra lectura.
        val eventPackage = event.packageName?.toString()
        if (SensitiveAppsStore.get(this).shouldBlock(eventPackage)) {
            SystemBridge.enterSensitive(eventPackage)
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // La tarjeta flotante propia no cambia la pantalla que hay debajo (y no saca de una app sensible).
        if (eventPackage == packageName && event.className?.startsWith("android.") == true) return
        SystemBridge.leaveSensitive()
        SystemBridge.onWindowChanged(
            eventPackage,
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
