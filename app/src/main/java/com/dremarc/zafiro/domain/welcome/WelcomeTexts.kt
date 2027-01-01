package com.dremarc.zafiro.domain.welcome

/**
 * Todos los textos de la lista de bienvenida, en un solo sitio para cambiarlos sin tocar la lógica.
 * Borrador: el texto final lo pone el chat principal. Se muestran con `tr(...)`; si cambias uno,
 * cambia también su clave en lang/en.json, lang/pt.json y lang/fr.json.
 */
object WelcomeTexts {
    const val TITLE = "Primeros pasos"
    const val SUBTITLE = "Dos cosas y ya conoces Zafiro."
    const val TALK_TITLE = "Habla con Zafiro"
    const val TALK_DETAIL = "Escribe o usa la voz y espera su respuesta."
    const val RADAR_TITLE = "Mira el Radar"
    const val RADAR_DETAIL = "Clima, dólar y pendientes del día."

    fun title(task: WelcomeTask): String = when (task) {
        WelcomeTask.TALK -> TALK_TITLE
        WelcomeTask.RADAR -> RADAR_TITLE
    }

    fun detail(task: WelcomeTask): String = when (task) {
        WelcomeTask.TALK -> TALK_DETAIL
        WelcomeTask.RADAR -> RADAR_DETAIL
    }
}
