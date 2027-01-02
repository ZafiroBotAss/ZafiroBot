package com.dremarc.zafiro.domain.routing

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.i18n.tr

/** Lo que no puede ir junto a Mi Google (datos privados no van a la web ni a servidores de terceros) y sus avisos. */
object FeatureExclusions {
    /** Aviso de antemano, para el subtítulo del interruptor de búsqueda web. */
    fun webSearchSubtitle(): String = tr("Si la activas, Mi Google se apaga: no pueden ir juntas.")

    fun googleSubtitle(): String = tr("Si lo activas, la búsqueda web y las Extensiones se apagan: no pueden ir juntas.")

    /** Mensaje al encender la web si eso apagó Mi Google; null si no hubo efecto. */
    fun afterWebSearchOn(before: AppSettings): String? =
        if (before.googleEnabled) tr("Búsqueda web activada: Mi Google se apagó porque no pueden ir juntas") else null

    /** Mensaje al encender Mi Google; nombra lo que se apagó; null si no se apagó nada. */
    fun afterGoogleOn(before: AppSettings): String? {
        val off = listOfNotNull(
            tr("la búsqueda web").takeIf { before.webSearchEnabled },
            tr("las Extensiones").takeIf { before.extensionsEnabled },
        )
        return if (off.isEmpty()) null else tr("Mi Google activado: {0} se apagó porque no pueden ir juntos", off.joinToString(" y "))
    }

    /** Mensaje al encender Extensiones si eso apagó Mi Google. */
    fun afterExtensionsOn(before: AppSettings): String? =
        if (before.googleEnabled) tr("Extensiones activadas: Mi Google se apagó porque no pueden ir juntas") else null
}

/** Qué falta para que Mi Google funcione. Mi Google lee Gmail, Calendar y Drive con los conectores de la cuenta de Claude, vía Claude Code. */
object GoogleReadiness {
    /**
     * [claudeCodeAvailable] false = no hay Claude Code; [driveConnected] false = Claude Code no ve el conector de
     * Google Drive en la cuenta (null = no se sabe). Devuelve un mensaje simple o null si no falta nada.
     */
    fun problem(claudeCodeAvailable: Boolean, driveConnected: Boolean?): String? = when {
        !claudeCodeAvailable ->
            tr("Mi Google necesita Claude Code y no lo encuentro. Instálalo en la Terminal (Ajustes → Claude) y vuelve a activar Mi Google.")
        driveConnected == false ->
            tr("Mi Google no encuentra el conector de Google Drive en tu cuenta de Claude. Conéctalo en claude.ai → Ajustes → Conectores y vuelve a activar Mi Google.")
        else -> null
    }
}
