package com.dremarc.zafiro.data.settings

/** Clave de ElevenLabs. Va aparte de AppSettings para que ni las copias ni el borrador de Ajustes la toquen. */
interface VoiceKeyStore {
    var elevenLabsKey: String
}
