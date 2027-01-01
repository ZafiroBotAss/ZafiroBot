package com.dremarc.zafiro.ui.settings

import java.text.Normalizer

internal enum class SettingsCategory(val title: String, val summary: String) {
    VOICE("Voz y micrófono", "Cómo te oye y cómo te habla"),
    ASSISTANT("Asistente y «Zafiro»", "Llamar a Zafiro, pendientes y memoria"),
    AI("IA y claves", "Modelo, claves y otras IA"),
    PRIVACY("Privacidad y seguridad", "Qué ve la IA, control de apps y voces en la nube"),
    CONNECTIONS("Conexiones y apps", "Google, Telegram, extensiones y mods"),
    ADVANCED("Avanzado", "Tema, idioma, actualizaciones y copias"),
}

internal enum class ItemKind { PAGE, SCREEN, CARD, SWITCH, LINK }

internal enum class SettingsItem(
    val kind: ItemKind,
    val title: String,
    val summary: String,
    val keywords: String = "",
) {
    MIC_PERMISSION(ItemKind.CARD, "Micrófono", "Permiso para que Zafiro te oiga", "permiso audio"),
    VOICE_OUTPUT(ItemKind.CARD, "Voz de las respuestas", "Qué voz te lee las respuestas y a qué velocidad", "tts voz nube gemini elevenlabs privado"),
    VOICE_STYLE(ItemKind.CARD, "Estilo de voz", "Amigable, neutral o breve"),
    SPEECH_ENGINE(ItemKind.CARD, "Reconocimiento de voz", "Cómo pasa tu voz a texto, con o sin internet", "stt vosk dictado offline"),
    LISTEN_DISTANCE(ItemKind.CARD, "Distancia de escucha", "Hasta dónde te oye y calibración", "aec ruido volumen"),
    BARGE_IN(ItemKind.CARD, "Interrumpir hablando", "Que se calle cuando le hablas encima", "barge-in callar"),
    TRANSCRIPT(ItemKind.CARD, "Transcripción", "Limpieza del texto y correcciones aprendidas", "dictado"),
    DEFAULT_ASSISTANT(ItemKind.CARD, "Asistente predeterminado", "Abrir Zafiro con el gesto o el botón de encendido", "assist"),
    WAKE_WORD(ItemKind.CARD, "Despertar con «Zafiro»", "Di «Zafiro» y se abre el panel de voz", "palabra activación vosk"),
    PENDING(ItemKind.SCREEN, "Pendientes", "Recordatorios y tareas por hacer", "avisos resumen"),
    MEMORY(ItemKind.SCREEN, "Memoria", "Recuerdos y carpeta de Obsidian"),
    OVERLAY_ORB(ItemKind.CARD, "Mostrar sobre otras apps", "El orbe pequeño encima de la app que usas", "superposición overlay"),
    QUICK_ACCESS(ItemKind.CARD, "Mosaico de Ajustes rápidos", "Abrir Zafiro desde la barra de notificaciones", "atajo"),
    BACKGROUND(ItemKind.PAGE, "Segundo plano", "Batería, inicio automático y última vez que funcionó", "hyperos xiaomi"),
    MODEL(ItemKind.PAGE, "Modelo", "Modelo que usa el chat"),
    FREE_AI(ItemKind.PAGE, "Otras IA", "Groq, Gemini, OpenAI, Mistral y muchas más", "claves api"),
    PHONE_AI(ItemKind.PAGE, "IA en el teléfono (Qwen)", "Responde sin internet, dentro de tu teléfono", "local offline llama shizuku memoria"),
    CLAUDE(ItemKind.PAGE, "Claude Code", "Clave opcional y personalidad", "anthropic prompt"),
    APPEARANCE(ItemKind.PAGE, "Apariencia y chat", "Búsqueda web por defecto"),
    AI_CONTEXT(ItemKind.PAGE, "Qué puede ver la IA", "Pendientes, calendario, notificaciones y más", "privacidad datos"),
    APP_CONTROL(ItemKind.PAGE, "Control de apps", "Apps que Zafiro puede tocar, con tu sí en cada paso", "lista confirmación"),
    CLOUD_PRIVACY(ItemKind.LINK, "Voces en la nube", "Apagadas salvo que las elijas; lo privado se lee con la voz del teléfono", "contenido privado gemini elevenlabs"),
    ACCESSIBILITY_PERMISSION(ItemKind.CARD, "Accesibilidad", "Leer la pantalla y tocar por ti, solo cuando lo pides"),
    NOTIFICATION_ACCESS(ItemKind.CARD, "Acceso a notificaciones", "Leerte tus notificaciones recientes"),
    CONNECTIONS(ItemKind.SCREEN, "Conexiones, modelo y uso", "Google Drive, Tasks, Canvas y servidores MCP"),
    MESSAGES(ItemKind.PAGE, "Mensajes por voz", "Telegram: token, chat y contactos"),
    EXTENSIONS(ItemKind.SCREEN, "Extensiones", "Servidores MCP y herramientas externas"),
    MODS(ItemKind.SCREEN, "Mods", "Paquetes de órdenes de voz y permisos"),
    BRIDGE(ItemKind.CARD, "Conexión con Claude Code", "Enlaces desde tu computadora, con clave", "zafiro_token puente"),
    DARK_THEME(ItemKind.SWITCH, "Tema oscuro", "Cambia el fondo de la app.", "hoja papel negra blanca"),
    LANGUAGE(ItemKind.PAGE, "Idioma · Language", "Descarga y elige el idioma de la app"),
    ABOUT(ItemKind.PAGE, "Actualizaciones", "Versión, novedades y GitHub"),
    BACKUP(ItemKind.PAGE, "Copia de seguridad", "Exportar y restaurar tus datos"),
    STORAGE(ItemKind.PAGE, "Almacenamiento", "Espacio usado y caché"),
}

internal data class CategoryLayout(val primary: List<SettingsItem>, val advanced: List<SettingsItem>) {
    val all: List<SettingsItem> get() = primary + advanced
}

internal const val MAX_PRIMARY = 5

internal val SETTINGS_CATALOG: Map<SettingsCategory, CategoryLayout> = linkedMapOf(
    SettingsCategory.VOICE to CategoryLayout(
        primary = listOf(SettingsItem.MIC_PERMISSION, SettingsItem.VOICE_OUTPUT, SettingsItem.VOICE_STYLE),
        advanced = listOf(SettingsItem.SPEECH_ENGINE, SettingsItem.LISTEN_DISTANCE, SettingsItem.BARGE_IN, SettingsItem.TRANSCRIPT),
    ),
    SettingsCategory.ASSISTANT to CategoryLayout(
        primary = listOf(SettingsItem.DEFAULT_ASSISTANT, SettingsItem.WAKE_WORD, SettingsItem.PENDING, SettingsItem.MEMORY),
        advanced = listOf(SettingsItem.OVERLAY_ORB, SettingsItem.QUICK_ACCESS, SettingsItem.BACKGROUND),
    ),
    SettingsCategory.AI to CategoryLayout(
        primary = listOf(SettingsItem.MODEL, SettingsItem.FREE_AI, SettingsItem.CLAUDE, SettingsItem.PHONE_AI),
        advanced = listOf(SettingsItem.APPEARANCE),
    ),
    SettingsCategory.PRIVACY to CategoryLayout(
        primary = listOf(
            SettingsItem.AI_CONTEXT,
            SettingsItem.APP_CONTROL,
            SettingsItem.CLOUD_PRIVACY,
            SettingsItem.ACCESSIBILITY_PERMISSION,
            SettingsItem.NOTIFICATION_ACCESS,
        ),
        advanced = emptyList(),
    ),
    SettingsCategory.CONNECTIONS to CategoryLayout(
        primary = listOf(SettingsItem.CONNECTIONS, SettingsItem.MESSAGES, SettingsItem.EXTENSIONS),
        advanced = listOf(SettingsItem.MODS, SettingsItem.BRIDGE),
    ),
    SettingsCategory.ADVANCED to CategoryLayout(
        primary = listOf(SettingsItem.DARK_THEME, SettingsItem.LANGUAGE, SettingsItem.ABOUT, SettingsItem.BACKUP),
        advanced = listOf(SettingsItem.STORAGE),
    ),
)

internal data class ItemPlace(val category: SettingsCategory, val advanced: Boolean)

internal fun placeOf(item: SettingsItem): ItemPlace {
    for ((category, layout) in SETTINGS_CATALOG) {
        if (item in layout.primary) return ItemPlace(category, false)
        if (item in layout.advanced) return ItemPlace(category, true)
    }
    error("Sin categoría: $item")
}

internal fun foldForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

internal fun searchSettings(query: String, translate: (String) -> String): List<SettingsItem> {
    val words = foldForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return SETTINGS_CATALOG.values.flatMap { it.all }.filter { item ->
        val haystack = foldForSearch(
            listOf(translate(item.title), translate(item.summary), item.title, item.summary, item.keywords).joinToString(" ")
        )
        words.all { it in haystack }
    }
}

internal enum class SetupStep(val title: String, val why: String, val action: String) {
    MICROPHONE("Micrófono", "Para que Zafiro te oiga cuando le hablas.", "Dar permiso"),
    ASSISTANT("Asistente predeterminado", "Para abrir Zafiro con el gesto o el botón de encendido.", "Elegir asistente"),
    OVERLAY("Mostrar sobre otras apps", "Para ver el orbe de Zafiro encima de la app que usas.", "Abrir permiso"),
    OFFLINE_VOICE("Voz sin internet", "La palabra «Zafiro» y el dictado sin internet necesitan este paquete (unos 50 MB).", "Ir a bajarlo"),
    ACCESSIBILITY("Accesibilidad", "Para que Zafiro toque las apps que le permitiste.", "Activar"),
}

internal data class SetupState(
    val microphone: Boolean,
    val assistant: Boolean,
    val overlay: Boolean,
    val offlineVoiceNeeded: Boolean,
    val offlineVoiceReady: Boolean,
    val appControlInUse: Boolean,
    val accessibility: Boolean,
)

internal data class SetupItem(val step: SetupStep, val done: Boolean)

internal fun setupChecklist(state: SetupState): List<SetupItem> = buildList {
    add(SetupItem(SetupStep.MICROPHONE, state.microphone))
    add(SetupItem(SetupStep.ASSISTANT, state.assistant))
    add(SetupItem(SetupStep.OVERLAY, state.overlay))
    if (state.offlineVoiceNeeded) add(SetupItem(SetupStep.OFFLINE_VOICE, state.offlineVoiceReady))
    if (state.appControlInUse) add(SetupItem(SetupStep.ACCESSIBILITY, state.accessibility))
}
