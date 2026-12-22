package com.dremarc.zafiro.data.voice

import java.util.Locale

/** Voz instalada en el motor, sin tipos de Android para poder probar la elección. */
data class VoiceOption(
    val name: String,
    val locale: Locale,
    val quality: Int,
    val latency: Int = 0,
    /** Necesita red: el texto leído sale hacia el proveedor del motor. */
    val online: Boolean = false,
    val installed: Boolean = true,
)

object VoiceSelection {
    const val MIN_RATE = 0.5f
    const val MAX_RATE = 2.0f
    const val DEFAULT_RATE = AudioTuning.Speech.DEFAULT_RATE

    /** Calidad «normal» de Android; por debajo solo se usa si no hay otra. */
    private const val DECENT_QUALITY = 300

    private val LATIN_AMERICA = setOf(
        "AR", "BO", "CL", "CO", "CR", "CU", "DO", "EC", "GT", "HN", "MX", "NI", "PA", "PE", "PR", "PY", "SV", "UY", "VE", "419",
    )
    private val HOME_COUNTRY = mapOf("es" to "US", "en" to "US", "pt" to "BR", "fr" to "FR")

    fun clampRate(rate: Float): Float = if (rate.isNaN()) DEFAULT_RATE else rate.coerceIn(MIN_RATE, MAX_RATE)

    const val MIN_PITCH = 0.7f
    const val MAX_PITCH = 1.4f
    const val DEFAULT_PITCH = AudioTuning.Speech.DEFAULT_PITCH

    fun clampPitch(pitch: Float): Float = if (pitch.isNaN()) DEFAULT_PITCH else pitch.coerceIn(MIN_PITCH, MAX_PITCH)

    /**
     * Voces utilizables del idioma, de mejor a peor. A igualdad de calidad va antes la que no sale
     * del teléfono.
     */
    fun rank(
        voices: List<VoiceOption>,
        language: String,
        country: String,
        offlineOnly: Boolean,
        networkAvailable: Boolean,
    ): List<VoiceOption> {
        val lang = iso3Language(language)
        return voices
            .filter { it.installed && iso3Language(it.locale.language) == lang }
            .filterNot { it.online && (offlineOnly || !networkAvailable) }
            .sortedWith(
                compareBy<VoiceOption> { if (it.quality >= DECENT_QUALITY) 0 else 1 }
                    .thenBy { regionRank(language, country, it.locale.country) }
                    .thenByDescending { it.quality }
                    .thenBy { it.online }
                    .thenBy { it.latency }
                    .thenBy { it.name },
            )
    }

    /** La voz elegida por el usuario si sigue siendo utilizable; si no, la mejor. null = la del motor. */
    fun pick(
        voices: List<VoiceOption>,
        language: String,
        country: String,
        preferred: String,
        offlineOnly: Boolean,
        networkAvailable: Boolean,
    ): VoiceOption? {
        val ranked = rank(voices, language, country, offlineOnly, networkAvailable)
        return ranked.firstOrNull { it.name == preferred } ?: ranked.firstOrNull()
    }

    private fun regionRank(language: String, userCountry: String, voiceCountry: String): Int {
        val voice = iso3Country(voiceCountry)
        val lang = language.lowercase()
        return when {
            userCountry.isNotBlank() && voice == iso3Country(userCountry) -> 0
            voice == iso3Country(HOME_COUNTRY[lang].orEmpty()) -> 1
            lang == "es" && LATIN_AMERICA.any { iso3Country(it) == voice } -> 2
            else -> 3
        }
    }

    // Algunos motores describen la voz con códigos de tres letras ("spa", "USA").
    private fun iso3Language(code: String): String =
        runCatching { Locale(code).isO3Language }.getOrDefault(code).lowercase()

    private fun iso3Country(code: String): String =
        if (code.length == 2) runCatching { Locale("", code).isO3Country }.getOrDefault(code).uppercase() else code.uppercase()
}
