package com.dremarc.zafiro.system

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppSendPolicyTest {

    private fun source(path: String): String {
        val here = File(System.getProperty("user.dir"))
        val module = if (File(here, "src/main/AndroidManifest.xml").exists()) here else File(here, "app")
        return File(module, "src/main/java/com/dremarc/zafiro/$path").readText()
    }

    @Test
    fun neverPressesSendInWhatsApp() {
        assertFalse(WhatsAppSendPolicy.mayPressSend("com.whatsapp"))
        assertFalse(WhatsAppSendPolicy.mayPressSend("com.whatsapp.w4b"))
        assertFalse(WhatsAppSendPolicy.mayPressSend(" Com.WhatsApp "))
    }

    @Test
    fun otherAppsKeepTheirConfirmedSend() {
        assertTrue(WhatsAppSendPolicy.mayPressSend("org.telegram.messenger"))
        assertTrue(WhatsAppSendPolicy.mayPressSend(null))
    }

    @Test
    fun voiceActionsDoNotClickSendInWhatsApp() {
        val actions = source("voice/PhoneActions.kt")
        assertFalse("PhoneActions no debe pulsar Enviar en WhatsApp", actions.contains("pressSendInWhatsApp"))
        assertFalse("PhoneActions no debe buscar el botón Enviar", actions.contains("SEND_LABELS"))
        assertFalse(actions.contains("confirmedSend = true"))
    }

    @Test
    fun bridgeChecksThePolicyBeforePressingSend() {
        val bridge = source("system/SystemBridge.kt")
        val check = bridge.indexOf("WhatsAppSendPolicy.mayPressSend(packageName)")
        val press = bridge.indexOf("stepClick(stepTimeoutMs, SEND_LABELS")
        assertTrue("SystemBridge debe consultar WhatsAppSendPolicy", check >= 0)
        assertTrue("La consulta debe ir antes de pulsar Enviar", press > check)
    }
}
