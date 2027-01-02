package com.dremarc.zafiro.domain.welcome

enum class WelcomeAction { OPEN_RADAR, OPEN_VOICE, NONE }

/** Siguiente paso: [text] y botón opcional. Los textos son claves en español (la UI hace tr()). */
data class NextStep(val text: String, val buttonLabel: String?, val action: WelcomeAction)

/**
 * Todos los textos de la guía. Son claves en español: la UI los muestra con tr(WelcomeTexts.X).
 * Si cambias uno, cambia su clave en lang/en.json, pt.json y fr.json.
 */
object WelcomeTexts {
    // 1. Bienvenida a pantalla completa
    const val WELCOME_TITLE = "Hola, soy Zafiro"
    const val WELCOME_TEXT = "Te ayudo con tu teléfono. Me hablas o me escribes."
    const val WELCOME_ROW_APPS = "Abro apps y pongo alarmas"
    const val WELCOME_ROW_REMIND = "Te recuerdo lo que me pidas"
    const val WELCOME_ROW_INFO = "Te digo el clima y el dólar"
    const val WELCOME_ROW_SAFE = "No llamo ni mando mensajes sin tu sí"
    const val WELCOME_START = "Empezar"
    const val WELCOME_SKIP = "Ahora no"

    // 2. Lista en Inicio
    const val LIST_TITLE = "Primeros pasos"
    const val PROGRESS = "{0} de 4"
    const val LIST_CLOSE = "Quitar la lista"
    const val SKIP_NOTICE = "La guía está en Ajustes."

    const val RADAR_TITLE = "Mira el Radar"
    const val RADAR_HELP = "Clima, dólar y próximo feriado"
    const val SPEAK_TITLE = "Háblale a Zafiro"
    const val SPEAK_HELP = "Di: «pon un temporizador de un minuto»"
    const val REMINDER_TITLE = "Pídele un recordatorio"
    const val REMINDER_HELP = "Di: «recuérdame tomar agua en 10 minutos»"
    const val TYPE_APP_TITLE = "Abre una app escribiendo"
    const val TYPE_APP_HELP = "En el Chat escribe: «abre YouTube»"

    // Frases exactas (sin comillas) para la pista de voz y para el Chat.
    const val PHRASE_SPEAK = "pon un temporizador de un minuto"
    const val PHRASE_REMINDER = "recuérdame tomar agua en 10 minutos"
    const val PHRASE_TYPE_APP = "abre YouTube"

    // Por qué un paso no se marcó (palabras simples) y la salida amable
    const val FAIL_TYPE_APP = "No encontré esa app. Prueba con otra que tengas."
    const val FAIL_SPEAK = "No te oí bien. Toca el botón y repítelo."
    const val FAIL_MIC = "No puedo usar el micrófono. Actívalo en los ajustes del teléfono."
    const val FAIL_REMINDER = "No pude crear el recordatorio. Revisa el permiso de notificaciones."
    const val FAIL_RADAR = "El Radar no tiene datos todavía. Revisa tu conexión."
    const val FAIL_GENERIC = "No salió esta vez. Vuelve a intentarlo."
    const val SKIP_STEP = "Saltar"
    const val SKIPPED_TAG = "(saltado)"

    // Pista en el panel de voz
    const val HINT_TRY = "Prueba a decir:"
    const val HINT_AUTOCHECK = "Cuando lo haga, se tacha solo en tu lista."

    // Hoja antes del permiso del micrófono
    const val MIC_TITLE = "Necesito oírte"
    const val MIC_BODY = "Android te va a preguntar si puedo usar el micrófono. Dile que sí."
    const val MIC_OK = "Entendido"
    const val MIC_LATER = "Ahora no"

    // 3. Tarjeta de terminado
    const val DONE_TITLE = "¡Ya sabes usarme!"
    const val DONE_LINE_1 = "Esta lista se borra sola."
    const val DONE_LINE_2 = "Si la quieres otra vez, está en Ajustes."
    const val QWEN_TITLE = "¿Y para conversar de todo?"
    const val QWEN_BODY = "Bájame una IA que funciona sin internet. Pesa unos 620 MB, mejor con Wi-Fi."
    const val QWEN_HOW = "Ver cómo"
    const val QWEN_PATH = "Ajustes > IA y claves > IA en el teléfono (Qwen)"
    const val QWEN_LATER = "Ahora no"

    // 4. Ajustes
    const val SETTINGS_TITLE = "Guía de inicio"
    const val SETTINGS_SUBTITLE = "Ver otra vez los primeros pasos"

    // 5. Respuestas fijas
    const val ANSWER_CAPABILITY = "Soy Zafiro. Abro apps, pongo alarmas, te recuerdo cosas y te digo el clima y el dólar. ¿Probamos algo?"
    const val ANSWER_GUIDE_BACK = "Listo, la guía está otra vez en Inicio."
    const val BUTTON_SHOW_GUIDE = "Ver guía"
    const val ALL_DONE = "Ya probaste lo principal. Pídeme lo que necesites, o mira la guía en Ajustes."
    const val NEXT_RADAR = "Empieza por el Radar. Ahí ves el clima, el dólar y el próximo feriado."
    const val NEXT_SPEAK = "Háblame. Toca el botón y di: «pon un temporizador de un minuto»."
    const val NEXT_REMINDER = "Pídeme un recordatorio. Di: «recuérdame tomar agua en 10 minutos»."
    const val NEXT_TYPE_APP = "Escribe aquí «abre YouTube» y la abro."
    const val BUTTON_OPEN_RADAR = "Abrir Radar"
    const val BUTTON_TALK = "Hablar con Zafiro"

    fun title(step: WelcomeStep): String = when (step) {
        WelcomeStep.RADAR -> RADAR_TITLE
        WelcomeStep.SPEAK -> SPEAK_TITLE
        WelcomeStep.REMINDER -> REMINDER_TITLE
        WelcomeStep.TYPE_APP -> TYPE_APP_TITLE
    }

    fun help(step: WelcomeStep): String = when (step) {
        WelcomeStep.RADAR -> RADAR_HELP
        WelcomeStep.SPEAK -> SPEAK_HELP
        WelcomeStep.REMINDER -> REMINDER_HELP
        WelcomeStep.TYPE_APP -> TYPE_APP_HELP
    }

    val failureReasons: List<String> = listOf(FAIL_TYPE_APP, FAIL_SPEAK, FAIL_MIC, FAIL_REMINDER, FAIL_RADAR, FAIL_GENERIC)

    /** [reason] si es una clave conocida; si no, el fallo genérico (nunca se enseña texto suelto sin traducir). */
    fun knownReason(reason: String): String = if (reason in failureReasons) reason else FAIL_GENERIC

    /** Razón por defecto de cada paso. */
    fun defaultFailure(step: WelcomeStep): String = when (step) {
        WelcomeStep.RADAR -> FAIL_RADAR
        WelcomeStep.SPEAK -> FAIL_SPEAK
        WelcomeStep.REMINDER -> FAIL_REMINDER
        WelcomeStep.TYPE_APP -> FAIL_TYPE_APP
    }

    /** Frase a decir (b, c) o a escribir (d). El Radar no lleva frase. */
    fun phrase(step: WelcomeStep): String? = when (step) {
        WelcomeStep.RADAR -> null
        WelcomeStep.SPEAK -> PHRASE_SPEAK
        WelcomeStep.REMINDER -> PHRASE_REMINDER
        WelcomeStep.TYPE_APP -> PHRASE_TYPE_APP
    }

    /** Siguiente paso con su texto y botón; null en [next] (todo hecho) da null. */
    fun nextStep(step: WelcomeStep?): NextStep? = when (step) {
        null -> null
        WelcomeStep.RADAR -> NextStep(NEXT_RADAR, BUTTON_OPEN_RADAR, WelcomeAction.OPEN_RADAR)
        WelcomeStep.SPEAK -> NextStep(NEXT_SPEAK, BUTTON_TALK, WelcomeAction.OPEN_VOICE)
        WelcomeStep.REMINDER -> NextStep(NEXT_REMINDER, BUTTON_TALK, WelcomeAction.OPEN_VOICE)
        WelcomeStep.TYPE_APP -> NextStep(NEXT_TYPE_APP, null, WelcomeAction.NONE)
    }
}
