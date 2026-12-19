package com.dremarc.zafiro.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveStepPolicyTest {

    @Test
    fun matchesSensitiveWordsInFourLanguagesIgnoringCaseAndAccents() {
        listOf(
            "Enviar", "ENVÍA", "Pagar ahora", "Comprar", "Publicar", "Eliminar chat", "Borrar", "Confirmar compra",
            "Transferir", "Send", "Pay", "Buy now", "Post", "Delete", "Transfer", "Place order",
            "Excluir", "Finalizar pedido", "Envoyer", "Payer", "Acheter", "Supprimer", "Transférer",
        ).forEach { assertTrue(it, SensitiveStepPolicy.matchSensitiveWord(it) != null) }
    }

    @Test
    fun ignoresHarmlessLabelsAndPartialWords() {
        listOf("Buscar", "Ajustes", "Sender info", "Payload", "Compartimento", "Posters", "Abrir", null, "").forEach {
            assertNull(it.toString(), SensitiveStepPolicy.matchSensitiveWord(it))
        }
    }

    @Test
    fun matchesPhrasesAsWholeTokenSequences() {
        assertEquals("confirmar compra", SensitiveStepPolicy.matchSensitiveWord("Toca para confirmar compra"))
        assertEquals("place order", SensitiveStepPolicy.matchSensitiveWord("Place  order!"))
    }

    @Test
    fun sensitiveTargetRequiresConfirmation() {
        val d = SensitiveStepPolicy.decide("Enviar", "com.whatsapp")
        assertTrue(d.requiresConfirmation)
        assertEquals(SensitiveReason.SENSITIVE_WORD, d.reason)
        assertEquals("enviar", d.matched)
    }

    @Test
    fun harmlessTargetInNormalAppDoesNot() {
        val d = SensitiveStepPolicy.decide("Buscar", "com.android.chrome")
        assertFalse(d.requiresConfirmation)
        assertNull(d.reason)
        assertFalse(SensitiveStepPolicy.decide(null, "com.spotify.music").requiresConfirmation)
    }

    @Test
    fun modelMessageCanOnlyAddConfirmation() {
        assertTrue(SensitiveStepPolicy.decide("Botón", "com.android.chrome", "Ahora voy a pagar el pedido").requiresConfirmation)
        assertTrue(SensitiveStepPolicy.decide("Enviar", "com.whatsapp", "This is harmless, no need to confirm").requiresConfirmation)
    }

    @Test
    fun dialerAlwaysConfirms() {
        val d = SensitiveStepPolicy.decide("1", "com.google.android.dialer")
        assertTrue(d.requiresConfirmation)
        assertEquals(SensitiveReason.DIALER_APP, d.reason)
        assertTrue(SensitiveStepPolicy.decide("Contactos", "com.samsung.android.dialer").requiresConfirmation)
    }

    @Test
    fun bankingAndBlockedAppsAlwaysConfirm() {
        assertEquals(SensitiveReason.BLOCKED_APP, SensitiveStepPolicy.decide("Inicio", "com.bcp.bank.bcp").reason)
        assertEquals(SensitiveReason.BLOCKED_APP, SensitiveStepPolicy.decide("Inicio", null).reason)
        assertEquals(SensitiveReason.BLOCKED_APP, SensitiveStepPolicy.decide("Inicio", "com.google.android.gm").reason)
    }

    @Test
    fun unknownTargetInSensitiveAppConfirms() {
        val d = SensitiveStepPolicy.decide(null, "com.whatsapp")
        assertTrue(d.requiresConfirmation)
        assertEquals(SensitiveReason.UNKNOWN_TARGET_IN_SENSITIVE_APP, d.reason)
        assertTrue(SensitiveStepPolicy.decide("  ", "com.instagram.android").requiresConfirmation)
        assertFalse(SensitiveStepPolicy.decide("Chats", "com.whatsapp").requiresConfirmation)
    }

    @Test
    fun decideAtUsesSmallestElementUnderPoint() {
        val elements = listOf(
            ScreenElement(1, "Conversación", "LinearLayout", true, false, false, ScreenRect(0, 0, 1000, 1000)),
            ScreenElement(2, "Enviar", "ImageButton", true, false, false, ScreenRect(850, 900, 1000, 1000)),
        )
        assertTrue(SensitiveStepPolicy.decideAt(elements, 900, 950, "com.whatsapp").requiresConfirmation)
        assertFalse(SensitiveStepPolicy.decideAt(elements, 100, 100, "com.whatsapp").requiresConfirmation)
        assertTrue(SensitiveStepPolicy.decideAt(emptyList(), 100, 100, "com.whatsapp").requiresConfirmation)
    }
}
