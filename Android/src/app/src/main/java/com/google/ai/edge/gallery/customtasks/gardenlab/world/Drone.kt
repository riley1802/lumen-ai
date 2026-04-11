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

/** Cardinal directions the drone can face. */
enum class Direction(val dx: Int, val dy: Int) {
  NORTH(0, -1),
  EAST(1, 0),
  SOUTH(0, 1),
  WEST(-1, 0);

  fun turnLeft(): Direction =
    when (this) {
      NORTH -> WEST
      WEST -> SOUTH
      SOUTH -> EAST
      EAST -> NORTH
    }

  fun turnRight(): Direction =
    when (this) {
      NORTH -> EAST
      EAST -> SOUTH
      SOUTH -> WEST
      WEST -> NORTH
    }

  companion object {
    fun parse(name: String): Direction? =
      when (name.lowercase()) {
        "n", "north" -> NORTH
        "e", "east" -> EAST
        "s", "south" -> SOUTH
        "w", "west" -> WEST
        "left", "l" -> WEST
        "right", "r" -> EAST
        "up", "u" -> NORTH
        "down", "d" -> SOUTH
        else -> null
      }
  }
}

/** Upgrades the drone can unlock. */
enum class Upgrade(val id: String, val cost: Int) {
  BIGGER_BATTERY("bigger_battery", 50),
  SCANNER_PLUS("scanner_plus", 80),
  AUTO_WATER("auto_water", 120);

  companion object {
    fun byId(id: String): Upgrade? = values().firstOrNull { it.id == id.lowercase() }
  }
}

/** Runtime state of the single drone. */
data class Drone(
  val x: Int,
  val y: Int,
  val facing: Direction,
  val energy: Int,
  val coins: Int,
  val inventory: Map<Species, Int> = emptyMap(),
  val upgrades: Set<Upgrade> = emptySet(),
) {
  val energyCap: Int get() = if (Upgrade.BIGGER_BATTERY in upgrades) 200 else 100
}
