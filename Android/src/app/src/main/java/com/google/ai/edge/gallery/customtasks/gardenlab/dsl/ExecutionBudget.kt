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

/**
 * Hard caps on a single script run.
 *
 * Enforced by the interpreter and the sim driver. Either limit firing ends the run cleanly with
 * a [BudgetExceeded] that the agent loop reports to the model as a normal end-of-run event.
 */
data class ExecutionBudget(
  val maxNodeVisits: Int = 100_000,
  val maxTicks: Int = 1_000,
) {
  class Counter(private val budget: ExecutionBudget) {
    private var visits = 0
    private var ticks = 0

    fun bumpNode() {
      visits += 1
      if (visits > budget.maxNodeVisits) {
        throw BudgetExceeded("max_node_visits")
      }
    }

    fun bumpTick() {
      ticks += 1
      if (ticks > budget.maxTicks) {
        throw BudgetExceeded("max_ticks")
      }
    }

    fun ticks(): Int = ticks
    fun visits(): Int = visits
  }
}
