/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.agent

import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ResponseParserTest {

  @Test
  fun `parses well-formed response`() {
    val raw = """
      Here you go:
      <critique>The drone wastes energy on corners.</critique>
      <script>
      def main():
          move("east")
      </script>
    """.trimIndent()
    val parsed = ResponseParser.parse(raw)
    assertNotNull(parsed)
    assertTrue(parsed!!.critique.contains("drone wastes"))
    assertTrue(parsed.script.contains("def main"))
  }

  @Test
  fun `returns null when script tag missing`() {
    val raw = "<critique>oops</critique> nothing here"
    assertNull(ResponseParser.parse(raw))
  }

  @Test
  fun `strips markdown fences`() {
    val raw = """
      <critique>ok</critique>
      <script>
      ```python
      def main():
          pass
      ```
      </script>
    """.trimIndent()
    val parsed = ResponseParser.parse(raw)
    assertNotNull(parsed)
    assertTrue(parsed!!.script.contains("def main"))
    assertTrue(!parsed.script.contains("```"))
  }
}

class ScriptValidatorTest {

  @Test
  fun `ok script validates`() {
    val result = ScriptValidator.validate(
      """
      def main():
          move("east")
      """.trimIndent()
    )
    assertTrue(result is ValidationResult.Ok)
  }

  @Test
  fun `parse error is caught`() {
    val result = ScriptValidator.validate("def main(: pass")
    assertTrue(result is ValidationResult.ParseFailed)
  }

  @Test
  fun `runtime error is caught`() {
    val result = ScriptValidator.validate(
      """
      def main():
          x = 1 / 0
      """.trimIndent()
    )
    assertTrue(result is ValidationResult.DryRunFailed)
  }
}

class AgentLoopTest {

  private class FakeStore : AgentGenerationsStore, AgentHintStore {
    val rows = mutableListOf<Generation>()
    private var nextId = 1L
    var hints = mutableListOf<String>()
    override suspend fun latestGeneration(): Generation? = rows.maxByOrNull { it.genNumber }
    override suspend fun recentGenerations(limit: Int): List<Generation> =
      rows.sortedByDescending { it.genNumber }.take(limit)
    override suspend fun insert(row: Generation): Long {
      val id = nextId++
      rows += row.copy(id = id)
      return id
    }
    override suspend fun latestOkScript(): String? =
      rows.filter { it.status == Generation.Status.OK }.maxByOrNull { it.genNumber }?.script
    override suspend fun pendingHints(): List<String> = hints.toList()
    override suspend fun clearHints() { hints.clear() }
  }

  @Test
  fun `happy path inserts an OK generation`() = runTest {
    val store = FakeStore()
    val llm = LlmCaller {
      """
      <critique>trivial</critique>
      <script>
      def main():
          move("east")
      </script>
      """.trimIndent()
    }
    val loop = AgentLoop(store, store, llm, now = { 0L })
    val gen = loop.iterateOnce()
    assertEquals(Generation.Status.OK, gen.status)
    assertEquals(1, store.rows.size)
  }

  @Test
  fun `llm returning no script tag saves compile_failed`() = runTest {
    val store = FakeStore()
    val llm = LlmCaller { "garbage" }
    val loop = AgentLoop(store, store, llm, now = { 0L })
    val gen = loop.iterateOnce()
    assertEquals(Generation.Status.COMPILE_FAILED, gen.status)
  }

  @Test
  fun `pending hints are cleared after iteration`() = runTest {
    val store = FakeStore()
    store.hints += "focus on roses"
    val llm = LlmCaller {
      """
      <critique>ok</critique>
      <script>
      def main():
          pass
      </script>
      """.trimIndent()
    }
    val loop = AgentLoop(store, store, llm, now = { 0L })
    loop.iterateOnce()
    assertTrue(store.hints.isEmpty())
  }
}
