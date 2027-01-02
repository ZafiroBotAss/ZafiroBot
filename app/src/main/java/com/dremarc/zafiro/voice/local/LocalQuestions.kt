package com.dremarc.zafiro.voice.local

import java.text.Normalizer
import java.util.Locale

/**
 * Reconoce frases enteras (no fragmentos) que se contestan sin IA. Ante la duda devuelve null
 * y la frase sigue su camino normal: «qué hora es en Tokio» o «cuánto cuesta el dólar» no son nuestras.
 */
object LocalQuestions {
    private const val MAX_CHARS = 200

    private val MARKS = Regex("\\p{M}+")
    private val DECIMAL_COMMA = Regex("(?<=\\d),(?=\\d)")
    private val SPACES = Regex("\\s+")

    private val PREFIX = Regex(
        """^(?:(?:zafiro|oye|oiga|hey|hola|disculpa|perdona|perdon|por favor|porfa|dime|me dices|me puedes decir|""" +
            """me podrias decir|puedes decirme|podrias decirme|quisiera saber|quiero saber|necesito saber|a ver|ok|vale|""" +
            """bueno|sabes|sabrias)\s+)+""",
    )
    private val SUFFIX = Regex("""(?:\s+(?:por favor|porfa|gracias|zafiro|ahora mismo|ahora|ya))+$""")
    private val MATH_PREFIX = Regex(
        """^(?:cuanto (?:es|son|da|seria|sale|resulta|vale|hace|dan)|calcula(?:me)?|calcular|resuelve|resolver|""" +
            """cual es el resultado de|dame el resultado de|el resultado de|resultado de)\s+""",
    )

    private val TIME = Regex(
        """^(?:que hora (?:es|son|tengo|tenemos)|que horas son|la hora(?: actual| que es)?|hora actual|""" +
            """tienes la hora|tiene la hora|sabes que hora es)$""",
    )
    private val DATE = Regex(
        """^(?:que dia es(?: hoy(?: dia)?)?|hoy que dia es|que dia de la semana es(?: hoy)?|que dia tenemos(?: hoy)?|""" +
            """a cuantos? estamos|a que (?:dia|fecha) estamos|en que (?:dia|fecha) estamos|en que dia de la semana estamos|""" +
            """que fecha es(?: hoy)?|que fecha tenemos(?: hoy)?|(?:cual es )?la fecha(?: de hoy| actual)?|fecha (?:de hoy|actual))$""",
    )

    private const val PHONE_WORD = "(?:telefono|celular|movil|cel)"
    private val BATTERY = Regex(
        """^(?:cuanta (?:bateria|carga)(?: me)?(?: tengo| queda| hay| tiene (?:mi|el) $PHONE_WORD)?(?: en (?:el|mi) $PHONE_WORD)?|""" +
            """(?:que|cuanto) (?:porcentaje|nivel) de bateria(?: tengo| me queda| queda| hay)?|""" +
            """como (?:esta|va|anda) (?:la|mi) bateria|(?:el )?(?:nivel|porcentaje) de (?:la |mi )?bateria|(?:la |mi )?bateria|""" +
            """cuanto (?:me )?queda de bateria|cuanto de bateria (?:tengo|me queda|queda)|que bateria (?:tengo|me queda|queda))$""",
    )
    private val CHARGING = Regex(
        """^(?:(?:estoy|esta|se esta|ya esta) (?:cargando|enchufado)(?: (?:el|mi) $PHONE_WORD)?|""" +
            """(?:el|mi) $PHONE_WORD (?:esta )?(?:cargando|enchufado)|tengo (?:el )?cargador puesto)$""",
    )

    private const val CAL_WORD = "(?:el|la|mi) (?:calendario|agenda)"
    private const val DAY_WORD = "(?:hoy|manana)"
    private const val EVENT_WORD = "(?:evento|compromiso|reunion|cita)"
    private val CAL_NEXT = Regex(
        """^(?:(?:cual|cuando) es )?(?:mi|el) proximo $EVENT_WORD(?: (?:en|de) $CAL_WORD)?$|""" +
            """^que (?:es lo )?proximo (?:que )?tengo en $CAL_WORD$""",
    )
    private val CAL_ASK = Regex(
        """^que (?:tengo|hay)(?: (?:apuntado|agendado|programado|anotado))?(?: para)?(?: $DAY_WORD)?(?: (?:en|de))? $CAL_WORD(?: $DAY_WORD)?$|""" +
            """^que (?:eventos|reuniones|citas|compromisos|actividades) (?:tengo|hay)(?: (?:para|en))?(?: $DAY_WORD)?(?: (?:en|de) $CAL_WORD)?$|""" +
            """^(?:tengo|hay) (?:algun evento|alguna reunion|alguna cita|algun compromiso|eventos|reuniones|citas|compromisos)(?: en $CAL_WORD)? $DAY_WORD$|""" +
            """^(?:mi |el )?(?:calendario|agenda)(?: de)? $DAY_WORD$""",
    )
    private val TOMORROW = Regex("""\bmanana\b""")
    private val TODAY = Regex("""\bhoy\b""")

    fun parse(text: String): LocalQuestion? {
        NoteQuestions.parse(text)?.let { return LocalQuestion.Notes(it) }
        val folded = normalize(text)
        if (folded.isEmpty() || folded.length > MAX_CHARS) return null
        val s = strip(folded)
        if (s.isEmpty()) return null
        return when {
            TIME.matches(s) -> LocalQuestion.Time
            DATE.matches(s) -> LocalQuestion.Date
            CHARGING.matches(s) -> LocalQuestion.Battery(asksCharging = true)
            BATTERY.matches(s) -> LocalQuestion.Battery()
            CAL_NEXT.matches(s) -> LocalQuestion.Calendar(CalendarDay.NEXT)
            CAL_ASK.matches(s) -> LocalQuestion.Calendar(
                when {
                    TOMORROW.containsMatchIn(s) -> CalendarDay.TOMORROW
                    TODAY.containsMatchIn(s) -> CalendarDay.TODAY
                    else -> CalendarDay.UPCOMING
                },
            )
            else -> math(s)
        }
    }

    private fun math(s: String): LocalQuestion? {
        val expression = MATH_PREFIX.replace(s, "").trim()
        if (expression.isEmpty() || !Calculator.isOperation(expression)) return null
        return LocalQuestion.Math(expression)
    }

    private fun strip(s: String): String {
        var out = PREFIX.replace(s, "")
        out = SUFFIX.replace(out, "")
        return out.trim()
    }

    /** Minúsculas, sin acentos, sin signos; deja letras, cifras, operadores y el punto decimal. */
    internal fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        val plain = MARKS.replace(Normalizer.normalize(lower, Normalizer.Form.NFD), "")
        val decimal = DECIMAL_COMMA.replace(plain, ".")
        val out = StringBuilder(decimal.length)
        for (i in decimal.indices) {
            val c = decimal[i]
            when {
                c in 'a'..'z' || c in '0'..'9' || c in "+-*/^()%" -> out.append(c)
                c == '×' -> out.append('*')
                c == '÷' -> out.append('/')
                c == '−' -> out.append('-')
                c == '.' && i > 0 && decimal[i - 1].isDigit() && i + 1 < decimal.length && decimal[i + 1].isDigit() -> out.append('.')
                else -> out.append(' ')
            }
        }
        return SPACES.replace(out, " ").trim()
    }
}
