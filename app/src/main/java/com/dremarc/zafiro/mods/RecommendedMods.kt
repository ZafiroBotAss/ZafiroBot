package com.dremarc.zafiro.mods

import com.dremarc.zafiro.data.voice.VoiceAddonSpec
import com.dremarc.zafiro.i18n.tr

/** Recomendados en la pantalla Mods. Añadir otro es una entrada en [RecommendedMods.all]. */
sealed interface RecommendedMod {
    val name: String
    val description: String
    val size: Long

    /** Complemento con código: una app aparte, fijada en [VoiceAddonSpec]. */
    data object ClaudeVoice : RecommendedMod {
        override val name: String get() = tr("Voz local claude")
        override val description: String
            get() = tr("Voz natural en español (México) que funciona sin conexión. Es una app aparte: sherpa-onnx con la voz Piper «claude».")
        override val size: Long = VoiceAddonSpec.SIZE
    }

    /** Mod declarativo incluido en la app; pasa por el validador y la revisión de permisos. */
    data class Bundled(
        val id: String,
        val asset: String,
        val sha256: String,
        override val size: Long,
        private val title: () -> String,
        private val summary: () -> String,
    ) : RecommendedMod {
        override val name: String get() = title()
        override val description: String get() = summary()
    }
}

object RecommendedMods {
    val all: List<RecommendedMod> = listOf(
        RecommendedMod.ClaudeVoice,
        RecommendedMod.Bundled(
            id = "ejemplo-musica",
            asset = "mods/ejemplo-musica.zmod",
            sha256 = "05d437882c68054497873125a8c88e2ca3692cfa5e011b3e07cfd05fc090d27b",
            size = 740,
            title = { tr("Música para concentrarse") },
            summary = { tr("Di «modo estudio» para poner música tranquila con un temporizador de 25 minutos, o sintoniza una radio.") },
        ),
    )
}
