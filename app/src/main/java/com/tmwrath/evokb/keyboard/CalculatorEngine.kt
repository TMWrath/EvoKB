package com.tmwrath.evokb.keyboard

import kotlin.math.*

object CalculatorEngine {
    data class CalcResult(val value: Double, val text: String)

    fun evaluate(expression: String): Result<CalcResult> = runCatching {
        val trimmed = expression.trim()
        if (trimmed.length > 240) error("Expression too long")
        val parser = Parser(trimmed)
        val value = parser.parse()
        if (value.isNaN()) error("Math escaped reality")
        if (!value.isFinite()) error("Divide by zero")
        CalcResult(value, format(value))
    }

    private fun format(value: Double): String {
        val rounded = round(value)
        if (abs(value - rounded) < 0.0000000001) {
            return if (abs(rounded) <= 9_007_199_254_740_992.0) {
                rounded.toLong().toString()
            } else {
                "%.0f".format(java.util.Locale.US, rounded)
            }
        }
        return "%.10f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val src: String) {
        private var pos = 0
        private var depth = 0

        fun parse(): Double {
            val v = expression()
            skip()
            if (pos != src.length) error("Unexpected '${src[pos]}'")
            return v
        }

        // + and -
        private fun expression(): Double {
            var v = term()
            while (true) {
                skip()
                v = when {
                    match('+') -> v + term()
                    match('-') -> v - term()
                    else -> return v
                }
            }
        }

        // explicit and implicit multiply/divide
        private fun term(): Double {
            var v = unary()
            while (true) {
                skip()
                v = when {
                    match('*') || match('×') -> v * unary()
                    match('/') || match('÷') -> {
                        val d = unary()
                        if (abs(d) < 0.000000000001) error("Divide by zero")
                        v / d
                    }
                    nextStartsImplicitFactor() -> v * unary()
                    else -> return v
                }
            }
        }

        // unary signs bind lower than exponent, so -2^2 = -(2^2)
        private fun unary(): Double {
            skip()
            return when {
                match('+') -> unary()
                match('-') -> -unary()
                else -> power()
            }
        }

        // right-associative exponent: 2^3^2 = 2^(3^2)
        private fun power(): Double {
            var v = postfix()
            skip()
            if (match('^')) v = v.pow(unary())
            return v
        }

        // postfix percent and factorial
        private fun postfix(): Double {
            var v = primary()
            while (true) {
                skip()
                v = when {
                    match('%') -> v / 100.0
                    match('!') -> factorial(v)
                    else -> return v
                }
            }
        }

        private fun primary(): Double {
            skip()
            if (match('(')) {
                depth++
                if (depth > 40) error("Too deep")
                val v = expression()
                skip()
                if (!match(')')) error("Missing )")
                depth--
                return v
            }
            if (match('√')) return sqrtChecked(unary())
            if (peekDigitOrDot()) return number()
            if (peekIdentStart()) {
                val name = ident().lowercase(java.util.Locale.US)
                return when (name) {
                    "pi" -> Math.PI
                    "π" -> Math.PI
                    "e" -> Math.E
                    "phi" -> 1.618033988749895
                    else -> function(name)
                }
            }
            error("Number expected")
        }

        private fun function(name: String): Double {
            skip()
            val arg = if (match('(')) {
                depth++
                if (depth > 40) error("Too deep")
                val first = expression()
                skip()
                val second = if (match(',')) expression() else null
                skip()
                if (!match(')')) error("Missing )")
                depth--
                applyFunction(name, first, second)
            } else {
                applyFunction(name, unary(), null)
            }
            return arg
        }

        private fun applyFunction(name: String, a: Double, b: Double?): Double = when (name) {
            "sqrt" -> sqrtChecked(a)
            "abs" -> abs(a)
            "ln" -> ln(a)
            "log" -> if (b == null) log10(a) else ln(b) / ln(a)
            "sin" -> sin(Math.toRadians(a))
            "cos" -> cos(Math.toRadians(a))
            "tan" -> tan(Math.toRadians(a))
            "asin" -> Math.toDegrees(asin(a))
            "acos" -> Math.toDegrees(acos(a))
            "atan" -> Math.toDegrees(atan(a))
            "pow" -> a.pow(b ?: error("pow needs 2 args"))
            "mod" -> a % (b ?: error("mod needs 2 args"))
            "min" -> min(a, b ?: error("min needs 2 args"))
            "max" -> max(a, b ?: error("max needs 2 args"))
            else -> error("Unknown function")
        }

        private fun sqrtChecked(v: Double): Double {
            if (v < 0.0) error("Math escaped reality")
            return sqrt(v)
        }

        private fun factorial(v: Double): Double {
            val n = round(v)
            if (abs(v - n) > 0.0000000001 || n < 0 || n > 170) error("Bad factorial")
            var out = 1.0
            for (i in 2..n.toInt()) out *= i.toDouble()
            return out
        }

        private fun number(): Double {
            skip()
            val start = pos
            var dot = false
            while (pos < src.length) {
                val c = src[pos]
                if (c.isDigit()) pos++
                else if (c == '.' && !dot) { dot = true; pos++ }
                else break
            }
            if (start == pos) error("Number expected")
            return src.substring(start, pos).toDouble()
        }

        private fun ident(): String {
            val start = pos
            while (pos < src.length && (src[pos].isLetter() || src[pos] == 'π')) pos++
            return src.substring(start, pos)
        }

        private fun skip() { while (pos < src.length && src[pos].isWhitespace()) pos++ }
        private fun peekDigitOrDot(): Boolean = pos < src.length && (src[pos].isDigit() || src[pos] == '.')
        private fun peekIdentStart(): Boolean = pos < src.length && (src[pos].isLetter() || src[pos] == 'π')
        private fun nextStartsImplicitFactor(): Boolean {
            skip()
            if (pos >= src.length) return false
            val c = src[pos]
            return c == '(' || c == '√' || c == 'π' || c.isLetter() || c.isDigit() || c == '.'
        }
        private fun match(c: Char): Boolean { if (pos < src.length && src[pos] == c) { pos++; return true }; return false }
    }
}
