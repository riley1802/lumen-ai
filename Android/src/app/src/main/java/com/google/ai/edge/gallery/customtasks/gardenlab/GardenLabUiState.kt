/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab

import com.google.ai.edge.gallery.customtasks.gardenlab.agent.Generation

/** UI state for the Garden Lab screen. */
data class GardenLabUiState(
  /** The currently running script in live mode. Loaded from the latest OK generation. */
  val currentScript: String = "",
  /** List of past generations, newest first. Used for the score curve and history panel. */
  val history: List<Generation> = emptyList(),
  /** Any errors surfaced by the sim during the live run. */
  val liveErrors: List<String> = emptyList(),
  /** Current live tick index (0..1000). */
  val liveTick: Int = 0,
  /** Current score of the live run (delta to the last run's score shown in UI). */
  val liveScore: Int = 0,
  /** True if the agent iteration is actively running. */
  val isIterating: Boolean = false,
  /** True if the periodic worker is paused. */
  val paused: Boolean = false,
  /** The current interval setting in minutes. */
  val intervalMin: Int = 30,
  /** Pending user hints that will be injected into the next iteration prompt. */
  val pendingHints: List<String> = emptyList(),
  /** Generation number of the currently-running script (or -1 if no generations yet). */
  val currentGeneration: Int = -1,
  /** True once the ViewModel has loaded its initial state from the DB. */
  val loaded: Boolean = false,
)
