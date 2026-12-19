package com.dremarc.zafiro.system

import com.dremarc.zafiro.data.settings.BridgeTokenStore
import com.dremarc.zafiro.voice.MessageChannel
import com.dremarc.zafiro.voice.VoiceCommand
import com.dremarc.zafiro.voice.requiresConfirmation
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class BridgeRequestTest {
    private val token = "s3cret"

    private fun parse(link: String) = BridgeRequest.parse(link, token)

    private fun args(vararg pairs: Pair<String, String>) = JsonObject(pairs.associate { it.first to JsonPrimitive(it.second) })

    @Test fun validActionIsParsedWithDecodedArgs() {
        val r = parse("zafiro://accion?nombre=reproducir_musica&args=%7B%22consulta%22%3A%22lo-fi%20beats%22%7D&token=s3cret&id=ab-12") as BridgeRequest.Action
        assertEquals("reproducir_musica", r.name)
        assertEquals("ab-12", r.requestId)
        assertEquals(JsonPrimitive("lo-fi beats"), r.args["consulta"])
    }

    @Test fun missingOrWrongTokenIsRejected() {
        assertTrue(parse("zafiro://accion?nombre=listar_apps&id=1") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://accion?nombre=listar_apps&token=otra&id=1") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://accion?nombre=listar_apps&token=s3cret2&id=1") is BridgeRequest.Rejected)
        assertTrue(BridgeRequest.parse("zafiro://accion?nombre=listar_apps&token=&id=1", "", BridgeActions.NAMES) is BridgeRequest.Rejected)
    }

    @Test fun rejectionKeepsTheRequestIdSoTheServerCanMatchIt() {
        assertEquals("zz9", parse("zafiro://accion?nombre=listar_apps&token=mala&id=zz9").requestId)
    }

    @Test fun wrongSchemeUnknownPathAndUnknownActionAreRejected() {
        assertTrue(parse("https://accion?nombre=listar_apps&token=s3cret") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://preguntar?texto=hola&token=s3cret") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://accion?nombre=borrar_todo&token=s3cret") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://accion?nombre=linterna&token=s3cret") is BridgeRequest.Rejected)
        assertTrue(parse("not a link") is BridgeRequest.Rejected)
    }

    @Test fun badArgumentsAreRejected() {
        assertTrue(parse("zafiro://accion?nombre=abrir_app&args=%5B1%5D&token=s3cret") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://accion?nombre=abrir_app&args=%7Bmal&token=s3cret") is BridgeRequest.Rejected)
        assertTrue(parse("zafiro://accion?nombre=abrir_app&args=%E0%A4%A&token=s3cret") is BridgeRequest.Rejected)
    }

    @Test fun plusSignIsKeptLiteral() {
        val r = parse("zafiro://accion?nombre=abrir_app&args=%7B%22nombre%22%3A%22a+b%22%7D&token=s3cret") as BridgeRequest.Action
        assertEquals(JsonPrimitive("a+b"), r.args["nombre"])
    }

    @Test fun everyActionNameBuildsACommand() {
        val samples = mapOf(
            "abrir_app" to args("nombre" to "Spotify"),
            "llamar" to args("contacto" to "Ana"),
            "whatsapp_mensaje" to args("contacto" to "Ana", "mensaje" to "hola"),
            "sms_mensaje" to args("telefono" to "+34 600 111 222", "mensaje" to "hola"),
            "reproducir_musica" to args("consulta" to "lofi"),
            "poner_alarma" to args("hora" to "7", "minuto" to "30"),
            "poner_temporizador" to args("segundos" to "300"),
            "abrir_mapa" to args("destino" to "Madrid"),
            "buscar_en_navegador" to args("consulta" to "tiempo"),
            "listar_apps" to args(),
            "leer_notificaciones" to args(),
        )
        assertEquals(BridgeActions.NAMES, samples.keys)
        samples.forEach { (name, a) -> assertTrue(name, BridgeActions.toCommand(name, a) is BridgeCommand.Ready) }
    }

    @Test fun callsAndMessagesRequireConfirmationOthersDoNot() {
        fun cmd(name: String, a: JsonObject) = (BridgeActions.toCommand(name, a) as BridgeCommand.Ready).command
        assertTrue(cmd("llamar", args("telefono" to "600111222")).requiresConfirmation())
        assertTrue(cmd("whatsapp_mensaje", args("telefono" to "600111222", "mensaje" to "hola")).requiresConfirmation())
        assertTrue(cmd("sms_mensaje", args("contacto" to "Ana", "mensaje" to "hola")).requiresConfirmation())
        assertFalse(cmd("abrir_app", args("nombre" to "Spotify")).requiresConfirmation())
        assertFalse(cmd("leer_notificaciones", args()).requiresConfirmation())
    }

    @Test fun messageKeepsChannelNumberAndText() {
        val c = (BridgeActions.toCommand("whatsapp_mensaje", args("telefono" to "600111222", "contacto" to "Ana", "mensaje" to " hola ")) as BridgeCommand.Ready).command
        assertEquals(VoiceCommand.SendMessage(MessageChannel.WHATSAPP, "Ana", "hola", "600111222", "Ana"), c)
    }

    @Test fun invalidArgumentsAreRefused() {
        assertTrue(BridgeActions.toCommand("poner_alarma", args("hora" to "25", "minuto" to "0")) is BridgeCommand.Invalid)
        assertTrue(BridgeActions.toCommand("poner_alarma", args("hora" to "7", "minuto" to "60")) is BridgeCommand.Invalid)
        assertTrue(BridgeActions.toCommand("poner_temporizador", args("segundos" to "0")) is BridgeCommand.Invalid)
        assertTrue(BridgeActions.toCommand("llamar", args("telefono" to "no es un número")) is BridgeCommand.Invalid)
        assertTrue(BridgeActions.toCommand("whatsapp_mensaje", args("contacto" to "Ana")) is BridgeCommand.Invalid)
        assertTrue(BridgeActions.toCommand("abrir_app", args()) is BridgeCommand.Invalid)
        assertTrue(BridgeActions.toCommand("desconocida", args()) is BridgeCommand.Invalid)
    }

    @Test fun sameTokenComparesWholeValue() {
        assertTrue(BridgeRequest.sameToken("abc", "abc"))
        assertFalse(BridgeRequest.sameToken("abc", "abd"))
        assertFalse(BridgeRequest.sameToken("abc", "abcd"))
        assertFalse(BridgeRequest.sameToken("", "abc"))
    }

    @Test fun generatedTokensAreLongHexAndDifferent() {
        val random = SecureRandom()
        val a = BridgeTokenStore.generate(random)
        val b = BridgeTokenStore.generate(random)
        assertEquals(48, a.length)
        assertTrue(a.all { it in "0123456789abcdef" })
        assertNotEquals(a, b)
    }
}
