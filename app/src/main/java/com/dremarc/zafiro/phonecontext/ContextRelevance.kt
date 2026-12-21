package com.dremarc.zafiro.phonecontext

import com.dremarc.zafiro.voice.fold

enum class Topic { TASKS, CALENDAR, NOTIFICATIONS, MEMORY, BATTERY }

/** Qué datos pide una frase (es, en, pt, fr). Sin coincidencias no se adjunta nada personal. */
object ContextRelevance {
    private const val FOLLOW_UP_WORDS = 6

    // "resume mi día", "qué tengo hoy": piden una vista general.
    private val OVERVIEW = Regex(
        """\b(?:que tengo(?! que (?:hacer para|decir))|que me toca|que hay para|mi dia|mi semana|mi manana|resum\w* (?:de )?(?:mi|el|la)|hoy|manana|esta semana|fin de semana|""" +
            """today|tomorrow|this week|my day|my week|what do i have|hoje|amanha|meu dia|minha semana|o que tenho|""" +
            """aujourd'?hui|demain|ma journee|ma semaine)\b""",
    )
    private val SPECIFIC = mapOf(
        Topic.TASKS to Regex(
            """\b(?:pendientes?|tareas?|recordatorios?|por hacer|olvid\w*|vence\w*|vencid\w*|tasks?|to-?dos?|reminders?|""" +
                """pendencias?|tarefas?|lembretes?|taches?|rappels?)\b""",
        ),
        Topic.CALENDAR to Regex(
            """\b(?:calendario|agenda|eventos?|reunion(?:es)?|citas?|cumpleanos|calendar|meetings?|appointments?|events?|""" +
                """schedule|compromissos?|reuniao|reunioes|calendrier|rendez-?vous|reunions?)\b""",
        ),
        Topic.NOTIFICATIONS to Regex("""\b(?:notificacion(?:es)?|avisos?|notifications?|notificacao|notificacoes|alertas?)\b"""),
        Topic.MEMORY to Regex(
            """\b(?:mis notas|mis recuerdos|memoria|recuerdas|sabes de mi|te dije|te conte|my notes|do you remember|about me|""" +
                """minhas notas|voce lembra|mes notes|tu te souviens)\b""",
        ),
        Topic.BATTERY to Regex("""\b(?:bateria|battery|batterie|cargador|cargar el telefono)\b"""),
    )

    fun topics(request: String, previous: String = ""): Set<Topic> {
        val found = match(request)
        if (found.isNotEmpty() || request.trim().split(Regex("""\s+""")).size > FOLLOW_UP_WORDS) return found
        // "¿y el primero?": una frase corta sigue hablando de lo anterior.
        return match(previous)
    }

    private fun match(text: String): Set<Topic> {
        val folded = fold(text)
        val found = SPECIFIC.filterValues { it.containsMatchIn(folded) }.keys.toMutableSet()
        if (OVERVIEW.containsMatchIn(folded)) {
            found += listOf(Topic.TASKS, Topic.CALENDAR, Topic.NOTIFICATIONS, Topic.MEMORY, Topic.BATTERY)
        }
        return found
    }
}
