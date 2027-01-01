package com.dremarc.zafiro.voice

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicePrivacyTest {

    @Test
    fun plainReplyWithoutPhoneDataCanUseCloudVoice() {
        val reply = VoiceCommand.Reply("La capital de Francia es París.")
        assertFalse(VoicePrivacy.speakPrivately(reply.speaksPrivateText(), false, false, false))
    }

    @Test
    fun replyBuiltWithPhoneDataIsPrivate() {
        val reply = VoiceCommand.Reply("Tienes dos pendientes para hoy.")
        assertTrue(VoicePrivacy.speakPrivately(reply.speaksPrivateText(), usedPhoneData = true, usedLocalNotes = false, privateTurnInContext = false))
    }

    @Test
    fun replyBuiltWithNotesOrPrivateContextIsPrivate() {
        assertTrue(VoicePrivacy.speakPrivately(false, usedPhoneData = false, usedLocalNotes = true, privateTurnInContext = false))
        assertTrue(VoicePrivacy.speakPrivately(false, usedPhoneData = false, usedLocalNotes = false, privateTurnInContext = true))
    }

    @Test
    fun privateCommandsStayPrivate() {
        assertTrue(VoicePrivacy.speakPrivately(true, false, false, false))
    }

    @Test
    fun controllerUsesThePrivacyRuleWhenSpeakingTheFinalReply() {
        val here = File(System.getProperty("user.dir"))
        val module = if (File(here, "src/main/AndroidManifest.xml").exists()) here else File(here, "app")
        val source = File(module, "src/main/java/com/dremarc/zafiro/voice/VoiceController.kt").readText()
        assertTrue(source.contains("usedPhoneData = data.personal"))
        // La voz dice el texto corto (spokenText); la regla de privacidad es la misma que antes.
        assertTrue(source.contains("say(spokenText, listenAfter = false, private = speakPrivately)"))
        assertFalse(source.contains("say(message, listenAfter = false, private = private)"))
        assertFalse(source.contains("say(spokenText, listenAfter = false, private = private)"))
    }
}
