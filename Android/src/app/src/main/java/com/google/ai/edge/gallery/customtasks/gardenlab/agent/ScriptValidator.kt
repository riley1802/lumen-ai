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
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.ParseError
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.parseScript
import com.google.ai.edge.gallery.customtasks.gardenlab.world.World

/** Outcome of validating a model-generated script. */
sealed class ValidationResult {
  object Ok : ValidationResult()
  data class ParseFailed(val message: String, val line: Int) : ValidationResult()
  data class DryRunFailed(val message: String) : ValidationResult()
}

/**
 * Checks a script before we let it become the "current" script.
 *
 * We parse it (catching obvious errors the LLM wrote) and then dry-run it for [dryRunTicks]
 * ticks against a clean world. If it parses and runs without a runtime error it's saved.
 *
 * This is the last line of defense against garbled or infinite-loop-ish output. The DSL is
 * already sandboxed-by-construction, so there's nothing hazardous to block — this is only about
 * not corrupting the generation history with broken scripts.
 */
object ScriptValidator {
  const val DRY_RUN_TICKS = 50
  const val DRY_RUN_VISITS = 20_000

  fun validate(source: String): ValidationResult {
    val program = try {
      parseScript(source)
    } catch (e: ParseError) {
      return ValidationResult.ParseFailed(
        message = e.message ?: "parse error",
        line = e.line,
      )
    } catch (e: Throwable) {
      return ValidationResult.ParseFailed(
        message = "parse error: ${e.message}",
        line = -1,
      )
    }
    val interp = Interpreter(
      ExecutionBudget(maxNodeVisits = DRY_RUN_VISITS, maxTicks = DRY_RUN_TICKS),
    )
    val result = interp.run(program, World.initial())
    if (result.error != null) {
      return ValidationResult.DryRunFailed(result.error)
    }
    return ValidationResult.Ok
  }
}
