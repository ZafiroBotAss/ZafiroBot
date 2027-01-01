package com.dremarc.zafiro.data.voice

/**
 * Artistas favoritos del usuario. Solo en el teléfono: ayudan al reconocedor y a elegir entre
 * alternativas, y nunca se envían a ningún servidor ni se escriben en el registro. Puro.
 */
object FavouriteArtists {
    const val MAX = 30
    private const val MAX_LEN = 40

    /** Sin espacios de más, sin repetidos (sin distinguir mayúsculas), como mucho [MAX]. */
    fun clean(names: List<String>): List<String> {
        val seen = HashSet<String>()
        val out = ArrayList<String>()
        for (raw in names) {
            val name = raw.trim().replace(SPACES, " ")
            if (name.length !in 2..MAX_LEN || !name.any(Char::isLetter)) continue
            if (seen.add(name.lowercase())) out += name
            if (out.size >= MAX) break
        }
        return out
    }

    fun contains(favourites: List<String>, name: String): Boolean {
        val key = CorrectionMap.key(name)
        return key.isNotEmpty() && favourites.any { CorrectionMap.key(it) == key }
    }

    private val SPACES = Regex("\\s+")
}

/**
 * Entre las alternativas del reconocedor, la que suena a un artista favorito, solo en la parte de
 * una orden de música. Si ninguna suena a uno (o no hay alternativas), la primera.
 */
object ArtistPreference {

    fun pick(alternatives: List<String>, favourites: List<String>): String? {
        val first = alternatives.firstOrNull() ?: return null
        if (alternatives.size < 2 || favourites.isEmpty()) return first
        val slots = alternatives.map { musicSlot(it) }
        // Solo se cambia la frase si la primera también es una orden de música.
        if (slots[0] == null) return first
        // Primero un favorito tal cual (el primero de la lista gana), luego uno que suene parecido.
        slots.indexOfFirst { it != null && FavouriteArtists.contains(favourites, it) }.takeIf { it >= 0 }?.let { return alternatives[it] }
        slots.indexOfFirst { slot -> slot != null && favourites.any { CorrectionLearner.similar(slot, it) } }
            .takeIf { it >= 0 }?.let { return alternatives[it] }
        return first
    }

    /** Lo que se pide tras «pon», «reproduce», «música de»…; null si no parece una orden de música. */
    internal fun musicSlot(text: String): String? {
        val match = SLOT.find(text.trim().trimEnd('.', ',', '!', '?')) ?: return null
        val slot = match.groupValues[1].replace(PLATFORM, "").trim()
        return slot.takeIf { it.any(Char::isLetter) }
    }

    private val SLOT = Regex(
        """^(?:pon(?:me|er|eme)?|reproduce|reproducir|toca|tocar|play|quiero escuchar|escuchar|joue|mets|met|toque|coloque|quero ouvir)\s+""" +
            """(?:(?:algo|música|musica|una canción|canciones|un tema|temas|musique|chansons|some music|music|songs)\s+(?:de|del|by|from|da|do)\s+)?(.+)$""",
        RegexOption.IGNORE_CASE,
    )
    private val PLATFORM = Regex("""\s+(?:en|on|in|sur|no|na)\s+(?:spotify|youtube|youtube music|deezer|amazon music)$""", RegexOption.IGNORE_CASE)
}
