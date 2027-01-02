package com.dremarc.zafiro.voice.local

import java.math.BigDecimal
import java.math.MathContext

sealed interface CalcResult {
    data class Value(val value: BigDecimal) : CalcResult
    data object DivisionByZero : CalcResult
    data object TooBig : CalcResult
    data object NegativeRoot : CalcResult
}

/**
 * Calculadora pequeña y segura para frases habladas: cifras o palabras («quince por cuatro»).
 * Descenso recursivo; nunca evalúa código. Precedencia normal: potencia, por/entre, más/menos.
 */
object Calculator {
    private const val MAX_TOKENS = 60
    private const val MAX_DIGITS = 30
    private const val MAX_MAGNITUDE = 24
    private const val MAX_EXPONENT = 1_000
    private val MC = MathContext.DECIMAL128

    private enum class Sym { PLUS, MINUS, TIMES, DIV, POW, LP, RP, PCT, SQRT, SQ, CUBE, DE }

    private sealed interface Tok {
        data class Num(val value: BigDecimal) : Tok
        data class Op(val sym: Sym) : Tok
    }

    private class Syntax : RuntimeException(null, null, false, false)
    private class Arith(val result: CalcResult) : RuntimeException(null, null, false, false)

    /** null si el texto no es una operación bien formada. */
    fun evaluate(expression: String): CalcResult? {
        val tokens = tokenize(expression) ?: return null
        return try {
            CalcResult.Value(Parser(tokens).run())
        } catch (e: Arith) {
            e.result
        } catch (e: Syntax) {
            null
        }
    }

    /** Es una operación válida y lleva al menos un operador: «15 por 4», no «15» ni «el pasaje». */
    fun isOperation(expression: String): Boolean {
        val tokens = tokenize(expression) ?: return false
        if (tokens.none { it is Tok.Op }) return false
        return evaluate(expression) != null
    }

    private val WORD_PCT = Regex("""\bpor ?ciento\b""")
    private val WORD_SQRT = Regex("""\braiz(?: cuadrada)?(?: de)?\b""")
    private val WORD_SQ = Regex("""\bal cuadrado\b""")
    private val WORD_CUBE = Regex("""\bal cubo\b""")
    private val WORD_POW = Regex("""\belevado a(?: la)?\b""")
    private val WORD_DIV = Regex("""\bdivididos? (?:entre|por)\b""")
    private val WORD_MUL = Regex("""\bmultiplicado (?:por|con)\b""")
    private val SYMBOLS = Regex("""([+\-*/^()%])""")
    private val X_BETWEEN_DIGITS = Regex("""(?<=\d)x(?=\d)""")
    private val SPACES = Regex("""\s+""")
    private val DIGITS = Regex("""\d+(?:\.\d+)?""")

    private fun tokenize(expression: String): List<Tok>? {
        var e = " $expression "
        e = WORD_PCT.replace(e, " % ")
        e = WORD_SQRT.replace(e, " sqrt ")
        e = WORD_SQ.replace(e, " sq ")
        e = WORD_CUBE.replace(e, " cube ")
        e = WORD_POW.replace(e, " ^ ")
        e = WORD_DIV.replace(e, " / ")
        e = WORD_MUL.replace(e, " * ")
        e = SYMBOLS.replace(e, " $1 ")
        e = X_BETWEEN_DIGITS.replace(e, " x ")
        val words = SPACES.split(e.trim()).filter { it.isNotEmpty() }.toMutableList()
        if (words.firstOrNull() in setOf("el", "la", "los", "las")) words.removeAt(0)
        if (words.isEmpty() || words.size > MAX_TOKENS) return null
        val out = ArrayList<Tok>()
        var i = 0
        while (i < words.size) {
            val w = words[i]
            val sym = SYMBOL_WORDS[w]
            when {
                sym != null -> { out += Tok.Op(sym); i++ }
                DIGITS.matches(w) -> {
                    if (w.length > MAX_DIGITS) return null
                    out += Tok.Num(BigDecimal(w)); i++
                }
                else -> {
                    val (value, next) = NumberWords.parse(words, i) ?: return null
                    out += Tok.Num(BigDecimal(value)); i = next
                }
            }
        }
        return out
    }

    private val SYMBOL_WORDS = mapOf(
        "+" to Sym.PLUS, "mas" to Sym.PLUS,
        "-" to Sym.MINUS, "menos" to Sym.MINUS,
        "*" to Sym.TIMES, "x" to Sym.TIMES, "por" to Sym.TIMES, "veces" to Sym.TIMES,
        "/" to Sym.DIV, "entre" to Sym.DIV, "dividido" to Sym.DIV,
        "^" to Sym.POW, "(" to Sym.LP, ")" to Sym.RP, "%" to Sym.PCT,
        "sqrt" to Sym.SQRT, "sq" to Sym.SQ, "cube" to Sym.CUBE, "de" to Sym.DE,
    )

    private class Parser(private val tokens: List<Tok>) {
        private var p = 0

        fun run(): BigDecimal {
            val v = expr()
            if (p != tokens.size) throw Syntax()
            return v
        }

        private fun peek(): Sym? = (tokens.getOrNull(p) as? Tok.Op)?.sym

        private fun expr(): BigDecimal {
            var v = term()
            while (true) {
                v = when (peek()) {
                    Sym.PLUS -> { p++; check(v + term()) }
                    Sym.MINUS -> { p++; check(v - term()) }
                    else -> return v
                }
            }
        }

        private fun term(): BigDecimal {
            var v = unary()
            while (true) {
                when (peek()) {
                    Sym.TIMES -> { p++; v = check(v.multiply(unary(), MC)) }
                    Sym.DIV -> {
                        p++
                        val d = unary()
                        if (d.signum() == 0) throw Arith(CalcResult.DivisionByZero)
                        v = check(v.divide(d, MC))
                    }
                    // «el 20% de 50»: «de» solo vale justo después de un porcentaje.
                    Sym.DE -> {
                        if ((tokens.getOrNull(p - 1) as? Tok.Op)?.sym != Sym.PCT) throw Syntax()
                        p++
                        v = check(v.multiply(unary(), MC))
                    }
                    else -> return v
                }
            }
        }

        private fun unary(): BigDecimal = when (peek()) {
            Sym.MINUS -> { p++; unary().negate() }
            Sym.PLUS -> { p++; unary() }
            else -> power()
        }

        private fun power(): BigDecimal {
            val base = postfix()
            if (peek() != Sym.POW) return base
            p++
            return pow(base, unary())
        }

        private fun postfix(): BigDecimal {
            var v = primary()
            while (true) {
                v = when (peek()) {
                    Sym.PCT -> { p++; v.divide(HUNDRED, MC) }
                    Sym.SQ -> { p++; check(v.multiply(v, MC)) }
                    Sym.CUBE -> { p++; check(v.multiply(v, MC).multiply(v, MC)) }
                    else -> return v
                }
            }
        }

        private fun primary(): BigDecimal {
            val t = tokens.getOrNull(p) ?: throw Syntax()
            p++
            return when {
                t is Tok.Num -> t.value
                t is Tok.Op && t.sym == Sym.LP -> {
                    val v = expr()
                    if (peek() != Sym.RP) throw Syntax()
                    p++
                    v
                }
                t is Tok.Op && t.sym == Sym.SQRT -> {
                    val a = primary()
                    if (a.signum() < 0) throw Arith(CalcResult.NegativeRoot)
                    val r = Math.sqrt(a.toDouble())
                    if (r.isNaN() || r.isInfinite()) throw Arith(CalcResult.TooBig)
                    BigDecimal.valueOf(r)
                }
                else -> throw Syntax()
            }
        }

        private fun pow(base: BigDecimal, exp: BigDecimal): BigDecimal {
            val integer = exp.signum() == 0 || exp.stripTrailingZeros().scale() <= 0
            if (integer) {
                val n = exp.toBigInteger()
                if (n.abs() > MAX_EXPONENT.toBigInteger()) throw Arith(CalcResult.TooBig)
                val k = n.toInt()
                if (k >= 0) return check(base.pow(k, MC))
                if (base.signum() == 0) throw Arith(CalcResult.DivisionByZero)
                return check(BigDecimal.ONE.divide(base.pow(-k, MC), MC))
            }
            val r = Math.pow(base.toDouble(), exp.toDouble())
            if (r.isNaN()) throw Arith(CalcResult.NegativeRoot)
            if (r.isInfinite()) throw Arith(CalcResult.TooBig)
            return check(BigDecimal.valueOf(r))
        }

        private fun check(v: BigDecimal): BigDecimal {
            if (v.signum() != 0 && v.precision() - v.scale() > MAX_MAGNITUDE) throw Arith(CalcResult.TooBig)
            return v
        }

        private companion object {
            val HUNDRED: BigDecimal = BigDecimal(100)
        }
    }
}

/** Números en palabras, de cero a 999 999 («veintiuno», «treinta y cinco», «dos mil quinientos»). */
internal object NumberWords {
    private val WORDS: Map<String, Int> = buildMap {
        val units = listOf(
            "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce",
            "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte",
        )
        units.forEachIndexed { n, w -> put(w, n) }
        put("un", 1); put("una", 1)
        put("veintiuno", 21); put("veintiun", 21); put("veintiuna", 21)
        listOf("veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve")
            .forEachIndexed { n, w -> put(w, 22 + n) }
        listOf("treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
            .forEachIndexed { n, w -> put(w, 30 + 10 * n) }
        put("cien", 100); put("ciento", 100)
        listOf("doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos", "novecientos")
            .forEachIndexed { n, w -> put(w, 200 + 100 * n); put(w.dropLast(2) + "as", 200 + 100 * n) }
    }

    /** Lee un número desde [start]; devuelve (valor, índice siguiente) o null si ahí no hay número. */
    fun parse(words: List<String>, start: Int): Pair<Int, Int>? {
        var total = 0
        var cur = 0
        var j = start
        var any = false
        var sawY = false
        var hadMil = false
        while (j < words.size) {
            val w = words[j]
            if (w == "mil") {
                if (hadMil) break
                total += (if (cur == 0) 1 else cur) * 1000
                cur = 0; hadMil = true; sawY = false; any = true; j++
                continue
            }
            if (w == "y") {
                val next = WORDS[words.getOrNull(j + 1)]
                val low = cur % 100
                if (!sawY && low in 30..90 && low % 10 == 0 && next != null && next in 1..9) { sawY = true; j++; continue }
                break
            }
            val v = WORDS[w] ?: break
            if (v == 0) {
                if (any) break
                return 0 to j + 1
            }
            val low = cur % 100
            val ok = when {
                v >= 100 -> cur == 0
                v >= 30 -> low == 0 && !sawY
                v >= 10 -> low == 0 && !sawY
                else -> (low == 0 && !sawY) || (sawY && low >= 30 && low % 10 == 0)
            }
            if (!ok) break
            cur += v
            any = true
            j++
            if (sawY && v < 10) sawY = false
        }
        return if (any) (total + cur) to j else null
    }
}
