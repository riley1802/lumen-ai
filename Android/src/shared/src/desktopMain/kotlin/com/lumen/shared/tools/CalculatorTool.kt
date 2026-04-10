package com.lumen.shared.tools

import kotlin.math.*

class CalculatorTool : AgentTool {
    override val name = "calculator"
    override val description = "Evaluate mathematical expressions. Supports +, -, *, /, ^, parentheses, and functions (sqrt, sin, cos, tan, log, abs)."
    override val parameterDescription = "expression: mathematical expression to evaluate"
    override val iconEmoji = "\uD83E\uDDEE"

    override suspend fun execute(parameters: Map<String, String>): ToolResult {
        val expr = parameters["expression"]
            ?: return ToolResult("No expression provided", isError = true)
        return try {
            val result = evaluate(expr)
            val formatted = if (result == result.toLong().toDouble()) {
                result.toLong().toString()
            } else {
                result.toBigDecimal().stripTrailingZeros().toPlainString()
            }
            ToolResult("$expr = $formatted")
        } catch (e: Exception) {
            ToolResult("Could not evaluate '$expr': ${e.message}", isError = true)
        }
    }

    companion object {
        fun evaluate(expression: String): Double {
            val parser = Parser(expression.replace(" ", ""))
            val result = parser.parseExpression()
            if (parser.pos < parser.input.length) {
                throw IllegalArgumentException("Unexpected character: '${parser.input[parser.pos]}'")
            }
            return result
        }
    }

    private class Parser(val input: String) {
        var pos = 0

        fun parseExpression(): Double {
            var result = parseTerm()
            while (pos < input.length) {
                when (input[pos]) {
                    '+' -> { pos++; result += parseTerm() }
                    '-' -> { pos++; result -= parseTerm() }
                    else -> break
                }
            }
            return result
        }

        private fun parseTerm(): Double {
            var result = parsePower()
            while (pos < input.length) {
                when (input[pos]) {
                    '*' -> { pos++; result *= parsePower() }
                    '/' -> {
                        pos++
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        result /= divisor
                    }
                    else -> break
                }
            }
            return result
        }

        private fun parsePower(): Double {
            var result = parseUnary()
            if (pos < input.length && input[pos] == '^') {
                pos++
                result = result.pow(parsePower())
            }
            return result
        }

        private fun parseUnary(): Double {
            if (pos < input.length && input[pos] == '-') {
                pos++
                return -parseUnary()
            }
            if (pos < input.length && input[pos] == '+') {
                pos++
                return parseUnary()
            }
            return parseAtom()
        }

        private fun parseAtom(): Double {
            if (pos < input.length && input[pos] == '(') {
                pos++ // skip '('
                val result = parseExpression()
                if (pos < input.length && input[pos] == ')') pos++ // skip ')'
                else throw IllegalArgumentException("Missing closing parenthesis")
                return result
            }

            val funcStart = pos
            while (pos < input.length && input[pos].isLetter()) pos++
            if (pos > funcStart) {
                val name = input.substring(funcStart, pos)
                // Check for known constants
                when (name.lowercase()) {
                    "pi" -> return PI
                    "e" -> return E
                }
                // It must be a function call — expect '('
                if (pos >= input.length || input[pos] != '(') {
                    throw IllegalArgumentException("Unknown identifier: '$name'")
                }
                pos++ // skip '('
                val arg = parseExpression()
                if (pos < input.length && input[pos] == ')') pos++
                else throw IllegalArgumentException("Missing closing parenthesis for $name")
                return applyFunction(name.lowercase(), arg)
            }

            return parseNumber()
        }

        private fun parseNumber(): Double {
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            if (pos == start) throw IllegalArgumentException("Expected a number at position $pos")
            return input.substring(start, pos).toDouble()
        }

        private fun applyFunction(name: String, arg: Double): Double = when (name) {
            "sqrt" -> sqrt(arg)
            "sin" -> sin(arg)
            "cos" -> cos(arg)
            "tan" -> tan(arg)
            "log" -> ln(arg)
            "log10" -> log10(arg)
            "abs" -> abs(arg)
            "ceil" -> ceil(arg)
            "floor" -> floor(arg)
            else -> throw IllegalArgumentException("Unknown function: '$name'")
        }
    }
}
