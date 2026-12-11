package com.atsushi.calculator

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Pure calculator logic: input state machine + expression evaluator.
 * No Android dependencies, so it is fully unit-testable on the JVM.
 *
 * The expression is stored with ASCII operators ('+', '-', '*', '/');
 * the UI maps them to display glyphs (×, ÷, −).
 */
data class CalculatorState(
    val expression: String = "",
    val justEvaluated: Boolean = false,
    val error: Boolean = false,
)

sealed interface CalcAction {
    data class Digit(val digit: Char) : CalcAction
    data object Dot : CalcAction
    data class Op(val op: Char) : CalcAction // '+', '-', '*', '/'
    data object Percent : CalcAction
    data object Negate : CalcAction
    data object OpenParen : CalcAction
    data object CloseParen : CalcAction
    data object Backspace : CalcAction
    data object Clear : CalcAction
    data object Equals : CalcAction
}

object CalculatorEngine {

    fun reduce(state: CalculatorState, action: CalcAction): CalculatorState =
        when (action) {
            is CalcAction.Digit -> onDigit(state, action.digit)
            CalcAction.Dot -> onDot(state)
            is CalcAction.Op -> onOp(state, action.op)
            CalcAction.Percent -> onPercent(state)
            CalcAction.Negate -> onNegate(state)
            CalcAction.OpenParen -> onOpenParen(state)
            CalcAction.CloseParen -> onCloseParen(state)
            CalcAction.Backspace -> onBackspace(state)
            CalcAction.Clear -> CalculatorState()
            CalcAction.Equals -> onEquals(state)
        }

    /** Live preview while typing; null when there is nothing meaningful to show. */
    fun preview(state: CalculatorState): String? {
        if (state.error || state.justEvaluated || state.expression.isEmpty()) return null
        // Only preview once a binary operator is present, so a lone "-5"
        // or a scientific result like "1e+12" does not preview itself.
        val expr = state.expression
        val hasBinaryOp = expr.indices.any { i ->
            i > 0 && expr[i] in "+-*/" &&
                (expr[i - 1].isDigit() || expr[i - 1] == ')' || expr[i - 1] == '%')
        }
        if (!hasBinaryOp) return null
        val value = evaluate(state.expression) ?: return null
        return formatResult(value)
    }

    // ---------------------------------------------------------------- input

    private fun onDigit(state: CalculatorState, digit: Char): CalculatorState {
        if (state.error || state.justEvaluated) {
            return CalculatorState(expression = digit.toString())
        }
        val expr = state.expression
        // Avoid "05": replace a lone leading zero in the current segment.
        val segmentStart = currentSegmentStart(expr)
        val segment = expr.substring(segmentStart)
        val next = if (segment == "0") expr.dropLast(1) + digit else expr + digit
        return state.copy(expression = next)
    }

    private fun onDot(state: CalculatorState): CalculatorState {
        if (state.error || state.justEvaluated) {
            return CalculatorState(expression = "0.")
        }
        val expr = state.expression
        // A dot right after ')' or '%' (or inside a scientific result)
        // would produce a meaningless "0." factor; ignore it.
        if (expr.isNotEmpty() && expr.last() in ")%") return state
        val segment = expr.substring(currentSegmentStart(expr))
        if ('.' in segment || 'e' in segment || 'E' in segment) return state
        val next = if (segment.isEmpty()) expr + "0." else expr + "."
        return state.copy(expression = next)
    }

    private fun onOp(state: CalculatorState, op: Char): CalculatorState {
        if (state.error) return state
        val expr = state.expression
        if (expr.isEmpty()) {
            return if (op == '-') state.copy(expression = "-") else state
        }
        val last = expr.last()
        val next = when {
            last == '(' -> if (op == '-') expr + op else expr
            last in "+-*/" -> when {
                // "5*-" is fine: '-' after '*' or '/' starts a negative number.
                op == '-' && (last == '*' || last == '/') -> expr + op
                // Replace the pending operator(s), e.g. "5*-" + "+" -> "5+".
                else -> expr.trimEnd { it in "+-*/" } + op
            }
            else -> expr + op
        }
        return state.copy(expression = next, justEvaluated = false)
    }

    private fun onPercent(state: CalculatorState): CalculatorState {
        if (state.error) return state
        val expr = state.expression
        if (expr.isEmpty() || expr.last() !in "0123456789)%") return state
        return state.copy(expression = expr + "%", justEvaluated = false)
    }

    private fun onNegate(state: CalculatorState): CalculatorState {
        if (state.error) return state
        val expr = state.expression
        if (expr.isEmpty()) return state.copy(expression = "-")
        if (expr.last() == '(') return state.copy(expression = expr + "-")
        val start = negateTargetStart(expr)
        // A '-' right before the segment is unary when it sits at the start
        // or directly after an operator or '('.
        val hasUnaryMinus = start > 0 && expr[start - 1] == '-' &&
            (start - 1 == 0 || expr[start - 2] in "+-*/(")
        val next = if (hasUnaryMinus) {
            expr.removeRange(start - 1, start)
        } else {
            expr.substring(0, start) + "-" + expr.substring(start)
        }
        return state.copy(expression = next, justEvaluated = false)
    }

    private fun onOpenParen(state: CalculatorState): CalculatorState {
        if (state.error || state.justEvaluated) return CalculatorState(expression = "(")
        return state.copy(expression = state.expression + "(")
    }

    private fun onCloseParen(state: CalculatorState): CalculatorState {
        if (state.error || state.justEvaluated) return state
        val expr = state.expression
        val open = expr.count { it == '(' } - expr.count { it == ')' }
        if (open <= 0 || expr.isEmpty() || expr.last() !in "0123456789)%") return state
        return state.copy(expression = expr + ")")
    }

    private fun onBackspace(state: CalculatorState): CalculatorState {
        if (state.error) return CalculatorState()
        return state.copy(
            expression = state.expression.dropLast(1),
            justEvaluated = false,
        )
    }

    private fun onEquals(state: CalculatorState): CalculatorState {
        if (state.error || state.expression.isEmpty()) return state
        val value = evaluate(state.expression)
            ?: return state.copy(error = true, justEvaluated = false)
        return CalculatorState(expression = formatResult(value), justEvaluated = true)
    }

    /**
     * Index where the value ± should negate starts: the current number
     * segment normally, the matching '(' for a trailing parenthesised
     * value, and the value before any trailing '%' signs.
     */
    private fun negateTargetStart(expr: String): Int {
        val base = expr.trimEnd('%')
        if (base.isNotEmpty() && base.last() == ')') {
            var depth = 0
            for (i in base.length - 1 downTo 0) {
                when (base[i]) {
                    ')' -> depth++
                    '(' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            return expr.length
        }
        return currentSegmentStart(base)
    }

    /** Index where the number segment currently being typed starts. */
    private fun currentSegmentStart(expr: String): Int {
        var i = expr.length
        while (i > 0 && (expr[i - 1].isDigit() || expr[i - 1] == '.')) i--
        // Include a scientific-notation exponent ("1.5e+12", "1.5e-10")
        // in the segment so ± and '.' treat the whole result as one number.
        val exponentStart = when {
            i >= 2 && (expr[i - 1] == '+' || expr[i - 1] == '-') &&
                (expr[i - 2] == 'e' || expr[i - 2] == 'E') -> i - 2
            i >= 1 && (expr[i - 1] == 'e' || expr[i - 1] == 'E') -> i - 1
            else -> -1
        }
        if (exponentStart > 0 && (expr[exponentStart - 1].isDigit() || expr[exponentStart - 1] == '.')) {
            i = exponentStart
            while (i > 0 && (expr[i - 1].isDigit() || expr[i - 1] == '.')) i--
        }
        return i
    }

    // ------------------------------------------------------------ evaluation

    /**
     * Evaluates an expression with + - * /, parentheses, unary minus,
     * postfix % (divide by 100) and implicit multiplication ("2(3+1)").
     * Unclosed parentheses are auto-closed. Returns null on any error
     * (syntax error, division by zero, non-finite result).
     */
    fun evaluate(rawExpression: String): Double? {
        val expr = rawExpression.trimEnd { it in "+-*/" }
        if (expr.isEmpty()) return null
        val missing = expr.count { it == '(' } - expr.count { it == ')' }
        if (missing < 0) return null
        val balanced = expr + ")".repeat(missing)
        return try {
            val parser = Parser(tokenize(balanced))
            val value = parser.parseExpression()
            if (!parser.atEnd() || !value.isFinite()) null else value
        } catch (e: ParseException) {
            null
        }
    }

    fun formatResult(value: Double): String {
        if (value == 0.0) return "0"
        val magnitude = abs(value)
        if (magnitude >= 1e12 || magnitude < 1e-9) {
            return String.format(java.util.Locale.US, "%.6e", value)
                .replace(Regex("0+e"), "e")
                .replace(".e", "e")
        }
        return BigDecimal(value)
            .setScale(10, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private class ParseException : Exception()

    private sealed interface Token {
        data class Number(val value: Double) : Token
        data class Symbol(val symbol: Char) : Token
    }

    private fun tokenize(expr: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            when {
                c.isDigit() || c == '.' -> {
                    var j = i
                    var dots = 0
                    while (j < expr.length && (expr[j].isDigit() || expr[j] == '.')) {
                        if (expr[j] == '.') dots++
                        j++
                    }
                    if (dots > 1) throw ParseException()
                    // Scientific notation ("1.5e+12"), as produced by
                    // formatResult, so a result can be reused in the
                    // next calculation instead of failing to parse.
                    if (j < expr.length && (expr[j] == 'e' || expr[j] == 'E')) {
                        var k = j + 1
                        if (k < expr.length && (expr[k] == '+' || expr[k] == '-')) k++
                        if (k < expr.length && expr[k].isDigit()) {
                            while (k < expr.length && expr[k].isDigit()) k++
                            j = k
                        } else {
                            throw ParseException()
                        }
                    }
                    val text = expr.substring(i, j)
                    tokens += Token.Number(text.toDoubleOrNull() ?: throw ParseException())
                    i = j
                }
                c in "+-*/()% " -> {
                    if (c != ' ') tokens += Token.Symbol(c)
                    i++
                }
                else -> throw ParseException()
            }
        }
        return tokens
    }

    private class Parser(private val tokens: List<Token>) {
        private var pos = 0

        fun atEnd(): Boolean = pos >= tokens.size

        private fun peek(): Token? = tokens.getOrNull(pos)

        private fun nextSymbol(): Char? = (peek() as? Token.Symbol)?.symbol

        private fun consume(symbol: Char): Boolean {
            if (nextSymbol() != symbol) return false
            pos++
            return true
        }

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                value = when {
                    consume('+') -> value + parseTerm()
                    consume('-') -> value - parseTerm()
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                value = when {
                    consume('*') -> value * parseFactor()
                    consume('/') -> {
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ParseException()
                        value / divisor
                    }
                    // Implicit multiplication: "2(3)", "(1+1)(2+2)", "3)4".
                    peek() is Token.Number || nextSymbol() == '(' -> value * parseFactor()
                    else -> return value
                }
            }
        }

        private fun parseFactor(): Double = when {
            consume('-') -> -parseFactor()
            consume('+') -> parseFactor()
            else -> parsePostfix()
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (consume('%')) value /= 100.0
            return value
        }

        private fun parsePrimary(): Double = when (val token = peek()) {
            is Token.Number -> {
                pos++
                token.value
            }
            is Token.Symbol -> {
                if (token.symbol != '(') throw ParseException()
                pos++
                val value = parseExpression()
                if (!consume(')')) throw ParseException()
                value
            }
            null -> throw ParseException()
        }
    }
}
