package com.atsushi.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorEngineTest {

    private fun type(vararg actions: CalcAction): CalculatorState =
        actions.fold(CalculatorState()) { state, action ->
            CalculatorEngine.reduce(state, action)
        }

    private fun digits(text: String): List<CalcAction> =
        text.map { CalcAction.Digit(it) }

    // ------------------------------------------------------------ evaluation

    @Test
    fun `addition and precedence`() {
        assertEquals(14.0, CalculatorEngine.evaluate("2+3*4")!!, 1e-9)
        assertEquals(20.0, CalculatorEngine.evaluate("(2+3)*4")!!, 1e-9)
        assertEquals(2.5, CalculatorEngine.evaluate("10/4")!!, 1e-9)
    }

    @Test
    fun `unary minus and implicit multiplication`() {
        assertEquals(-6.0, CalculatorEngine.evaluate("2*-3")!!, 1e-9)
        assertEquals(8.0, CalculatorEngine.evaluate("2(3+1)")!!, 1e-9)
        assertEquals(6.0, CalculatorEngine.evaluate("(1+1)(1+2)")!!, 1e-9)
    }

    @Test
    fun `percent divides by 100`() {
        assertEquals(0.5, CalculatorEngine.evaluate("50%")!!, 1e-9)
        assertEquals(20.0, CalculatorEngine.evaluate("200*10%")!!, 1e-9)
    }

    @Test
    fun `unclosed parentheses are auto-closed`() {
        assertEquals(20.0, CalculatorEngine.evaluate("(2+3)*4")!!, 1e-9)
        assertEquals(9.0, CalculatorEngine.evaluate("3*(1+2")!!, 1e-9)
    }

    @Test
    fun `errors return null`() {
        assertNull(CalculatorEngine.evaluate("1/0"))
        assertNull(CalculatorEngine.evaluate("1+*2"))
        assertNull(CalculatorEngine.evaluate(")1("))
        assertNull(CalculatorEngine.evaluate(""))
    }

    @Test
    fun `trailing operator is ignored when evaluating`() {
        assertEquals(2.0, CalculatorEngine.evaluate("2+")!!, 1e-9)
        assertEquals(1.0, CalculatorEngine.evaluate("((1)")!!, 1e-9)
    }

    @Test
    fun `formatting trims trailing zeros`() {
        assertEquals("0.3", CalculatorEngine.formatResult(0.1 + 0.2))
        assertEquals("14", CalculatorEngine.formatResult(14.0))
        assertEquals("0", CalculatorEngine.formatResult(-0.0))
    }

    // ----------------------------------------------------------------- input

    @Test
    fun `typing a full expression and pressing equals`() {
        val state = type(
            *digits("12").toTypedArray(),
            CalcAction.Op('+'),
            *digits("3").toTypedArray(),
            CalcAction.Equals,
        )
        assertEquals("15", state.expression)
        assertTrue(state.justEvaluated)
    }

    @Test
    fun `digit after equals starts a new expression`() {
        val state = type(
            *digits("2").toTypedArray(),
            CalcAction.Op('+'),
            *digits("2").toTypedArray(),
            CalcAction.Equals,
            *digits("5").toTypedArray(),
        )
        assertEquals("5", state.expression)
    }

    @Test
    fun `operator after equals continues from the result`() {
        val state = type(
            *digits("2").toTypedArray(),
            CalcAction.Op('+'),
            *digits("2").toTypedArray(),
            CalcAction.Equals,
            CalcAction.Op('*'),
            *digits("3").toTypedArray(),
            CalcAction.Equals,
        )
        assertEquals("12", state.expression)
    }

    @Test
    fun `second dot in a segment is ignored`() {
        val state = type(
            *digits("1").toTypedArray(),
            CalcAction.Dot,
            *digits("2").toTypedArray(),
            CalcAction.Dot,
            *digits("3").toTypedArray(),
        )
        assertEquals("1.23", state.expression)
    }

    @Test
    fun `operator replaces pending operator`() {
        val state = type(
            *digits("5").toTypedArray(),
            CalcAction.Op('+'),
            CalcAction.Op('*'),
            *digits("2").toTypedArray(),
            CalcAction.Equals,
        )
        assertEquals("10", state.expression)
    }

    @Test
    fun `minus after multiply starts a negative number`() {
        val state = type(
            *digits("5").toTypedArray(),
            CalcAction.Op('*'),
            CalcAction.Op('-'),
            *digits("3").toTypedArray(),
            CalcAction.Equals,
        )
        assertEquals("-15", state.expression)
    }

    @Test
    fun `negate toggles the current segment sign`() {
        val negated = type(
            *digits("12").toTypedArray(),
            CalcAction.Op('+'),
            *digits("3").toTypedArray(),
            CalcAction.Negate,
        )
        assertEquals("12+-3", negated.expression)

        val restored = CalculatorEngine.reduce(negated, CalcAction.Negate)
        assertEquals("12+3", restored.expression)
    }

    @Test
    fun `division by zero shows error and digit restarts`() {
        val errored = type(
            *digits("1").toTypedArray(),
            CalcAction.Op('/'),
            *digits("0").toTypedArray(),
            CalcAction.Equals,
        )
        assertTrue(errored.error)

        val restarted = CalculatorEngine.reduce(errored, CalcAction.Digit('7'))
        assertEquals("7", restarted.expression)
    }

    @Test
    fun `preview shows the running result`() {
        val state = type(
            *digits("2").toTypedArray(),
            CalcAction.Op('+'),
            *digits("3").toTypedArray(),
            CalcAction.Op('*'),
            *digits("4").toTypedArray(),
        )
        assertEquals("14", CalculatorEngine.preview(state))
    }

    @Test
    fun `leading zero is replaced`() {
        val state = type(*digits("05").toTypedArray())
        assertEquals("5", state.expression)
    }

    // ------------------------------------------------- scientific notation

    @Test
    fun `scientific notation evaluates`() {
        assertEquals(1.0e12 + 1, CalculatorEngine.evaluate("1e+12+1")!!, 1e-3)
        assertEquals(3.0e-10, CalculatorEngine.evaluate("1.5e-10*2")!!, 1e-18)
        assertNull(CalculatorEngine.evaluate("1e+"))
    }

    @Test
    fun `calculation continues from a scientific result`() {
        val state = type(
            *digits("9999999").toTypedArray(),
            CalcAction.Op('*'),
            *digits("9999999").toTypedArray(),
            CalcAction.Equals,
            CalcAction.Op('+'),
            *digits("1").toTypedArray(),
            CalcAction.Equals,
        )
        assertEquals(false, state.error)
        assertEquals("9.999998e+13", state.expression)
    }

    @Test
    fun `negate toggles a scientific result as a whole`() {
        val negated = CalculatorEngine.reduce(
            CalculatorState(expression = "1.5e+12", justEvaluated = true),
            CalcAction.Negate,
        )
        assertEquals("-1.5e+12", negated.expression)

        val restored = CalculatorEngine.reduce(negated, CalcAction.Negate)
        assertEquals("1.5e+12", restored.expression)
    }

    // ------------------------------------------------------------ edge input

    @Test
    fun `negate applies to a parenthesised value`() {
        val negated = type(
            CalcAction.OpenParen,
            *digits("2").toTypedArray(),
            CalcAction.CloseParen,
            CalcAction.Negate,
        )
        assertEquals("-(2)", negated.expression)
        assertEquals("-2", CalculatorEngine.reduce(negated, CalcAction.Equals).expression)
    }

    @Test
    fun `negate applies to a percent value`() {
        val negated = type(
            *digits("50").toTypedArray(),
            CalcAction.Percent,
            CalcAction.Negate,
        )
        assertEquals("-50%", negated.expression)
        assertEquals("-0.5", CalculatorEngine.reduce(negated, CalcAction.Equals).expression)
    }

    @Test
    fun `dot after closing paren is ignored`() {
        val state = type(
            CalcAction.OpenParen,
            *digits("2").toTypedArray(),
            CalcAction.CloseParen,
            CalcAction.Dot,
        )
        assertEquals("(2)", state.expression)
    }

    @Test
    fun `preview is null for a lone negative number`() {
        val state = type(
            *digits("5").toTypedArray(),
            CalcAction.Negate,
        )
        assertEquals("-5", state.expression)
        assertNull(CalculatorEngine.preview(state))
    }
}
