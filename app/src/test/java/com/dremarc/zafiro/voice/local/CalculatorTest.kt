package com.dremarc.zafiro.voice.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {
    private fun calc(expr: String): String {
        val r = Calculator.evaluate(expr)
        assertTrue("$expr -> $r", r is CalcResult.Value)
        return LocalAnswers.number((r as CalcResult.Value).value, "en")
    }

    @Test
    fun basicAndPrecedence() {
        assertEquals("60", calc("15 por 4"))
        assertEquals("19", calc("15 + 4"))
        assertEquals("20", calc("100 entre 5"))
        assertEquals("11", calc("5 mas 3 veces 2"))
        assertEquals("16", calc("(5 + 3) * 2"))
        assertEquals("50", calc("2 + 3 * 4 ^ 2"))
        assertEquals("3", calc("menos 5 mas 8"))
        assertEquals("1024", calc("2 ^ 10"))
        assertEquals("9", calc("3 al cuadrado"))
        assertEquals("8", calc("2 al cubo"))
    }

    @Test
    fun decimalsAndRounding() {
        assertEquals("12.5", calc("100 entre 8"))
        assertEquals("0.333333", calc("1 / 3"))
        assertEquals("0.3", calc("0.1 + 0.2"))
        assertEquals("5", calc("2.5 por 2"))
    }

    @Test
    fun percentAndRoots() {
        assertEquals("10", calc("el 20% de 50"))
        assertEquals("10", calc("20 por ciento de 50"))
        assertEquals("0.5", calc("50%"))
        assertEquals("9", calc("raiz de 81"))
        assertEquals("12", calc("raiz cuadrada de 144"))
        assertEquals("1.414214", calc("raiz de 2"))
        assertEquals(CalcResult.NegativeRoot, Calculator.evaluate("raiz de (0 - 4)"))
    }

    @Test
    fun divisionByZeroAndBigNumbers() {
        assertEquals(CalcResult.DivisionByZero, Calculator.evaluate("5 entre 0"))
        assertEquals(CalcResult.DivisionByZero, Calculator.evaluate("5 / (3 - 3)"))
        assertEquals("999998000001", calc("999999 por 999999"))
        assertEquals("100000000000000000000", calc("10 ^ 20"))
        assertEquals(CalcResult.TooBig, Calculator.evaluate("10 ^ 30"))
        assertEquals(CalcResult.TooBig, Calculator.evaluate("2 ^ 100000"))
    }

    @Test
    fun spokenNumbers() {
        assertEquals("60", calc("quince por cuatro"))
        assertEquals("56", calc("veintiuno mas treinta y cinco"))
        assertEquals("20", calc("cien entre cinco"))
        assertEquals("3500", calc("mil quinientos mas dos mil"))
        assertEquals("2500", calc("dos mil quinientos mas cero"))
        assertEquals("123", calc("ciento veinte mas tres"))
        assertEquals("400", calc("doscientas por dos"))
        assertEquals("84", calc("cuarenta y dos por dos"))
        assertEquals("1000", calc("mil mas cero"))
    }

    @Test
    fun malformedIsNull() {
        assertNull(Calculator.evaluate(""))
        assertNull(Calculator.evaluate("5 mas"))
        assertNull(Calculator.evaluate("cinco seis"))
        assertNull(Calculator.evaluate("treinta cinco mas uno"))
        assertNull(Calculator.evaluate("pasaje por 3"))
        assertNull(Calculator.evaluate("(1 + 2"))
        assertNull(Calculator.evaluate("de 5"))
    }

    @Test
    fun needsAnOperator() {
        assertFalse(Calculator.isOperation("5"))
        assertFalse(Calculator.isOperation("quince"))
        assertFalse(Calculator.isOperation("el pasaje a cusco"))
        assertTrue(Calculator.isOperation("5 mas 3"))
    }
}
