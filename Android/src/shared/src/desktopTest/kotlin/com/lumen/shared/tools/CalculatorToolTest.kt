package com.lumen.shared.tools

import kotlinx.coroutines.test.runTest
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CalculatorToolTest {

    private val tool = CalculatorTool()

    @Test
    fun evaluates_basic_arithmetic() {
        assertEquals(5.0, CalculatorTool.evaluate("2+3"))
        assertEquals(6.0, CalculatorTool.evaluate("2*3"))
        assertEquals(2.0, CalculatorTool.evaluate("6/3"))
        assertEquals(1.0, CalculatorTool.evaluate("4-3"))
    }

    @Test
    fun evaluates_operator_precedence() {
        assertEquals(7.0, CalculatorTool.evaluate("1+2*3"))
        assertEquals(10.0, CalculatorTool.evaluate("2+2*4"))
        assertEquals(14.0, CalculatorTool.evaluate("2*3+2*4"))
    }

    @Test
    fun evaluates_parentheses() {
        assertEquals(9.0, CalculatorTool.evaluate("(1+2)*3"))
        assertEquals(20.0, CalculatorTool.evaluate("(2+2)*(3+2)"))
    }

    @Test
    fun evaluates_exponentiation() {
        assertEquals(8.0, CalculatorTool.evaluate("2^3"))
        assertEquals(1024.0, CalculatorTool.evaluate("2^10"))
    }

    @Test
    fun evaluates_unary_minus() {
        assertEquals(-5.0, CalculatorTool.evaluate("-5"))
        assertEquals(-1.0, CalculatorTool.evaluate("-3+2"))
    }

    @Test
    fun evaluates_functions() {
        assertEquals(2.0, CalculatorTool.evaluate("sqrt(4)"))
        assertEquals(12.0, CalculatorTool.evaluate("sqrt(144)"))
        assertEquals(5.0, CalculatorTool.evaluate("abs(-5)"))
    }

    @Test
    fun evaluates_constants() {
        assertEquals(PI, CalculatorTool.evaluate("pi"))
    }

    @Test
    fun evaluates_combined_expression() {
        val result = CalculatorTool.evaluate("2^10+sqrt(144)")
        assertEquals(1036.0, result)
    }

    @Test
    fun handles_spaces() {
        assertEquals(5.0, CalculatorTool.evaluate("2 + 3"))
        assertEquals(6.0, CalculatorTool.evaluate(" 2 * 3 "))
    }

    @Test
    fun handles_decimals() {
        assertEquals(3.5, CalculatorTool.evaluate("1.5+2"))
        assertEquals(0.5, CalculatorTool.evaluate("1/2"))
    }

    @Test
    fun division_by_zero_throws() = runTest {
        val result = tool.execute(mapOf("expression" to "1/0"))
        assertTrue(result.isError)
        assertTrue(result.content.contains("Division by zero"))
    }

    @Test
    fun invalid_expression_returns_error() = runTest {
        val result = tool.execute(mapOf("expression" to "2+*3"))
        assertTrue(result.isError)
    }

    @Test
    fun missing_parameter_returns_error() = runTest {
        val result = tool.execute(emptyMap())
        assertTrue(result.isError)
        assertTrue(result.content.contains("No expression"))
    }

    @Test
    fun successful_execution_returns_formatted_result() = runTest {
        val result = tool.execute(mapOf("expression" to "2+3"))
        assertFalse(result.isError)
        assertTrue(result.content.contains("= 5"))
    }
}
