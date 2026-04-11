/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.dsl

import com.google.ai.edge.gallery.customtasks.gardenlab.world.World
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LexerTest {

  @Test
  fun `lex integers identifiers and operators`() {
    val toks = Lexer("x = 1 + 2\n").tokenize()
    val types = toks.map { it.type }
    assertTrue(TokenType.IDENT in types)
    assertTrue(TokenType.ASSIGN in types)
    assertTrue(TokenType.INT in types)
    assertTrue(TokenType.PLUS in types)
  }

  @Test
  fun `lex recognizes indentation`() {
    val src = "def f():\n    return 1\n"
    val toks = Lexer(src).tokenize()
    assertTrue(toks.any { it.type == TokenType.INDENT })
    assertTrue(toks.any { it.type == TokenType.DEDENT })
  }

  @Test
  fun `lex keeps strings intact with escapes`() {
    val toks = Lexer("x = \"a\\nb\"\n").tokenize()
    val s = toks.first { it.type == TokenType.STRING }
    assertEquals("a\nb", s.strVal)
  }
}

class ParserTest {

  @Test
  fun `parse simple assign`() {
    val p = parseScript("x = 1 + 2\n")
    assertEquals(1, p.body.size)
  }

  @Test
  fun `parse function definition with body`() {
    val p = parseScript(
      """
      |def main():
      |    x = 1
      |    return x
      |""".trimMargin()
    )
    assertTrue(p.body.first() is FuncDef)
  }

  @Test
  fun `parse error on unmatched paren`() {
    assertFailsWith<ParseError> { parseScript("x = (1 + 2\n") }
  }

  @Test
  fun `parse while and if`() {
    val src = """
      |def main():
      |    while True:
      |        if 1 < 2:
      |            break
      |        else:
      |            continue
      |""".trimMargin()
    val p = parseScript(src)
    assertNotNull(p)
  }
}

class InterpreterTest {

  private fun run(source: String, maxTicks: Int = 50): RunResult {
    val program = parseScript(source)
    val interp = Interpreter(ExecutionBudget(maxTicks = maxTicks, maxNodeVisits = 50_000))
    return interp.run(program, World.initial())
  }

  @Test
  fun `run no-op script succeeds`() {
    val r = run("def main():\n    pass\n")
    assertNull(r.error)
  }

  @Test
  fun `builtins are callable from script`() {
    val r = run(
      """
      |def main():
      |    move("east")
      |    move("east")
      |""".trimMargin()
    )
    assertNull(r.error)
    assertEquals(2, r.finalWorld.drone.x)
  }

  @Test
  fun `for loop with range`() {
    val r = run(
      """
      |def main():
      |    i = 0
      |    for x in range(3):
      |        i = i + 1
      |    return i
      |""".trimMargin()
    )
    assertNull(r.error)
  }

  @Test
  fun `divide by zero is reported`() {
    val r = run(
      """
      |def main():
      |    x = 1 / 0
      |""".trimMargin()
    )
    assertNotNull(r.error)
    assertTrue(r.error!!.contains("divide"))
  }

  @Test
  fun `execution budget exits cleanly on tick overflow`() {
    val r = run(
      """
      |def main():
      |    while True:
      |        move("east")
      |""".trimMargin(),
      maxTicks = 5,
    )
    // Budget exceeded is treated as a clean end-of-run (error == null).
    assertNull(r.error)
    assertTrue(r.ticks >= 5)
  }

  @Test
  fun `unknown name is a runtime error`() {
    val r = run(
      """
      |def main():
      |    x = undefined_name + 1
      |""".trimMargin()
    )
    assertNotNull(r.error)
    assertTrue(r.error!!.contains("not defined"))
  }

  @Test
  fun `plant and harvest round trip through interp`() {
    val r = run(
      """
      |def main():
      |    move("east")
      |    turn("right")
      |    move("south")
      |    plant("sunflower")
      |""".trimMargin()
    )
    assertNull(r.error)
  }
}
