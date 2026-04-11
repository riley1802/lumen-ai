/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.world

/**
 * Objective, numerical score for a finished run. Pure function of the final [World].
 *
 * Formula:
 * `coins + 5 * plants_harvested - 10 * plants_died - max(0, idle_ticks - 50)`
 *
 * This is the only scoring surface. There is no LLM-as-judge / self-grading — the agent loop
 * feeds this number back to the model unchanged so improvements are measurable.
 */
object Score {
  fun compute(world: World): Int {
    val d = world.drone
    val idlePenalty = maxOf(0, world.idleTicks - 50)
    return d.coins + 5 * world.harvestedCount - 10 * world.diedCount - idlePenalty
  }
}
