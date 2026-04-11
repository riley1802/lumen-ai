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
 * A thing the drone can do in a single tick.
 *
 * [Sim.step] maps each action to a state change. Actions that fail (walking into water, planting
 * on grass, etc.) still consume the tick but cost no energy and result in an error entry on the
 * run log.
 */
sealed class Action {
  /** Walk one tile in the drone's current facing. */
  object Move : Action()

  /** Rotate the drone. */
  data class Turn(val dir: TurnDirection) : Action()

  /** Drop a seed on the tile the drone is standing on. */
  data class Plant(val species: Species) : Action()

  /** Water the tile the drone is standing on (and neighbors if [Upgrade.AUTO_WATER]). */
  object Water : Action()

  /** Harvest the plant on the tile the drone is standing on. */
  object Harvest : Action()

  /** No-op tick. Regenerates energy if the drone is on grass. */
  object Idle : Action()

  /** Buy an upgrade. */
  data class Buy(val upgrade: Upgrade) : Action()
}

/** A rotation. `AROUND` is 180 degrees. */
enum class TurnDirection { LEFT, RIGHT, AROUND }
