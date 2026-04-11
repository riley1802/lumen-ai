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

import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.ExecutionBudget
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.Interpreter
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.RunResult
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.parseScript
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Score
import com.google.ai.edge.gallery.customtasks.gardenlab.world.World

/** A persisted generation row, as the agent loop sees it. */
data class Generation(
  val id: Long,
  val genNumber: Int,
  val ts: Long,
  val script: String,
  val score: Int,
  val critique: String,
  val logSummary: String,
  val status: Status,
) {
  enum class Status { OK, COMPILE_FAILED, RUNTIME_ERROR }
}

/** Callable the agent uses to talk to the LLM. Fake-able in tests. */
fun interface LlmCaller {
  /** Sends [prompt] to the model and returns the raw response. Suspends until done. */
  suspend fun send(prompt: String): String
}

/** Minimal interface the loop needs for persistence — implemented by the Room-backed DAO. */
interface AgentGenerationsStore {
  suspend fun latestGeneration(): Generation?
  suspend fun recentGenerations(limit: Int): List<Generation>
  suspend fun insert(row: Generation): Long
  suspend fun latestOkScript(): String?
}

/** Source of user-typed/voiced hints to include in the next prompt. */
interface AgentHintStore {
  suspend fun pendingHints(): List<String>
  suspend fun clearHints()
}

/**
 * One bounded async iteration.
 *
 * Algorithm (mirrors the spec):
 * 1. Load current script + last 10 generations + pending hints.
 * 2. Run current script on `World.initial(SEED)`, measure score.
 * 3. Build prompt, call the LLM.
 * 4. Parse & validate the returned script.
 * 5. Save a Generation row (status = OK / COMPILE_FAILED / RUNTIME_ERROR).
 * 6. Clear consumed hints.
 *
 * The returned Generation is the one we just saved.
 */
class AgentLoop(
  private val generations: AgentGenerationsStore,
  private val hints: AgentHintStore,
  private val llm: LlmCaller,
  private val now: () -> Long = { System.currentTimeMillis() },
) {
  suspend fun iterateOnce(): Generation {
    val current = loadCurrentScript()
    val history = generations.recentGenerations(limit = 10)
    val pendingHints = hints.pendingHints()
    val lastGenNumber = history.firstOrNull()?.genNumber ?: -1
    val nextGenNumber = lastGenNumber + 1

    // Step 1: run the current script and measure its score.
    val runResult = runScript(current)
    val runScore = Score.compute(runResult.finalWorld)

    // Step 2: build the prompt + ask the model.
    val scoreHistory = history.map { it.genNumber to it.score }.reversed()
    val prompt = Prompts.buildIterationPrompt(
      currentScript = current,
      lastResult = runResult,
      scoreHistory = scoreHistory,
      pendingHints = pendingHints,
    )
    val raw = try {
      llm.send(prompt)
    } catch (e: Throwable) {
      // LLM blew up — save a runtime_error generation so the user sees *something* happened.
      val row = Generation(
        id = 0L,
        genNumber = nextGenNumber,
        ts = now(),
        script = current,
        score = runScore,
        critique = "LLM call failed: ${e.message}",
        logSummary = Prompts.runSummary(runResult),
        status = Generation.Status.RUNTIME_ERROR,
      )
      val id = generations.insert(row)
      return row.copy(id = id)
    }

    // Step 3: parse the response, retry once if no <script> tag.
    val parsed = ResponseParser.parse(raw) ?: run {
      // Retry once with a nudge.
      val retry = try {
        llm.send(prompt + "\n\nREMINDER: end your reply with <critique>...</critique><script>...</script>.")
      } catch (_: Throwable) { "" }
      ResponseParser.parse(retry)
    }
    if (parsed == null) {
      val row = Generation(
        id = 0L,
        genNumber = nextGenNumber,
        ts = now(),
        script = current,
        score = runScore,
        critique = "model emitted no <script> block",
        logSummary = Prompts.runSummary(runResult),
        status = Generation.Status.COMPILE_FAILED,
      )
      val id = generations.insert(row)
      return row.copy(id = id)
    }

    // Step 4: validate.
    val validation = ScriptValidator.validate(parsed.script)
    val status = when (validation) {
      is ValidationResult.Ok -> Generation.Status.OK
      is ValidationResult.ParseFailed -> Generation.Status.COMPILE_FAILED
      is ValidationResult.DryRunFailed -> Generation.Status.RUNTIME_ERROR
    }
    val diagnostic = when (validation) {
      is ValidationResult.Ok -> null
      is ValidationResult.ParseFailed -> "line ${validation.line}: ${validation.message}"
      is ValidationResult.DryRunFailed -> validation.message
    }

    // Step 5: if valid, the new script becomes current. If not, keep the old one.
    val savedScript = if (status == Generation.Status.OK) parsed.script else current
    val savedCritique = if (diagnostic == null) parsed.critique else "${parsed.critique}\n[validator: $diagnostic]"

    val row = Generation(
      id = 0L,
      genNumber = nextGenNumber,
      ts = now(),
      script = savedScript,
      score = runScore,
      critique = savedCritique,
      logSummary = Prompts.runSummary(runResult),
      status = status,
    )
    val id = generations.insert(row)

    // Step 6: clear consumed hints.
    if (pendingHints.isNotEmpty()) hints.clearHints()

    return row.copy(id = id)
  }

  /** Loads the current script — either the latest valid one or the seed if none exists. */
  private suspend fun loadCurrentScript(): String {
    return generations.latestOkScript() ?: Prompts.SEED_SCRIPT
  }

  /** Runs a script against a fresh world with the production budget. */
  fun runScript(source: String): RunResult {
    val program = try {
      parseScript(source)
    } catch (e: Throwable) {
      // Broken current script — feed back an empty result with an error so the model sees it.
      return RunResult(
        finalWorld = World.initial(),
        actionLog = emptyList(),
        logLines = emptyList(),
        error = "parse: ${e.message}",
        ticks = 0,
        visits = 0,
      )
    }
    val interp = Interpreter(ExecutionBudget())
    return interp.run(program, World.initial())
  }
}
