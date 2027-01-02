package com.dremarc.zafiro.voice.offline

import com.dremarc.zafiro.data.radar.Briefing
import com.dremarc.zafiro.data.whatsapp.voice.WhatsAppVoiceAnswer
import com.dremarc.zafiro.data.whatsapp.voice.WhatsAppVoiceCommand
import com.dremarc.zafiro.voice.local.LocalQuestion

/**
 * Lo que la voz necesita para funcionar sin IA ni internet. Se arma en AppContainer con lambdas para que
 * PhoneActions y VoiceController se puedan probar sin Android. Nada de esto sale del teléfono.
 */
class OfflineServices(
    /** Una sola comprobación de red: sin internet no se prueba ninguna IA en la nube. */
    val online: () -> Boolean = { true },
    /** Responde hora, fecha, batería, cuentas y calendario sin IA. */
    val localAnswer: suspend (LocalQuestion) -> String = { "" },
    /** Lee los chats de WhatsApp guardados en el teléfono; la respuesta es privada. */
    val whatsApp: suspend (WhatsAppVoiceCommand) -> WhatsAppVoiceAnswer = { WhatsAppVoiceAnswer("") },
    /** Lo último que guardó el Radar (clima, dólar, feriado) para contestar sin conexión. */
    val savedBriefing: () -> Briefing? = { null },
)
