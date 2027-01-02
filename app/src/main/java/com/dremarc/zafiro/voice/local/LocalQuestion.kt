package com.dremarc.zafiro.voice.local

/** Preguntas que el teléfono contesta solo, sin IA y sin internet. */
sealed interface LocalQuestion {
    data object Time : LocalQuestion
    data object Date : LocalQuestion

    /** [asksCharging]: preguntó si está cargando, no cuánta batería queda. */
    data class Battery(val asksCharging: Boolean = false) : LocalQuestion
    data class Calendar(val day: CalendarDay) : LocalQuestion

    /** [expression] ya viene normalizada (minúsculas, sin acentos, sin signos de pregunta). */
    data class Math(val expression: String) : LocalQuestion

    /** Notas de la bóveda (privadas: nunca se dicen con una voz en la nube). */
    data class Notes(val question: NoteQuestion) : LocalQuestion
}

enum class CalendarDay {
    TODAY,
    TOMORROW,

    /** «Cuál es mi próximo evento»: solo el siguiente. */
    NEXT,

    /** «Qué eventos tengo»: los siguientes, sin decir un día. */
    UPCOMING,
}
