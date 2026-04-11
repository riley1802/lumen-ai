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

/** Side length of the grid. */
const val GRID_SIZE = 8

/** Fixed seed used across all iterations and live-mode sessions. */
const val WORLD_SEED: Long = 1337L

/**
 * Immutable snapshot of the world at a single tick.
 *
 * This is a pure Kotlin data class. `Sim.step(world, action)` returns a new [World]; the old one
 * is never mutated. Same `(world, action)` always produces the same output — determinism is the
 * contract that makes the agent loop reproducible.
 */
data class World(
  val tick: Int,
  val tiles: List<List<Tile>>,
  val drone: Drone,
  val harvestedCount: Int = 0,
  val diedCount: Int = 0,
  val idleTicks: Int = 0,
  val errors: List<String> = emptyList(),
) {
  fun tileAt(x: Int, y: Int): Tile? =
    if (x in 0 until GRID_SIZE && y in 0 until GRID_SIZE) tiles[y][x] else null

  fun withTile(x: Int, y: Int, tile: Tile): World {
    val newTiles =
      tiles.mapIndexed { ry, row ->
        if (ry != y) row
        else row.mapIndexed { rx, t -> if (rx != x) t else tile }
      }
    return copy(tiles = newTiles)
  }

  fun withDrone(newDrone: Drone): World = copy(drone = newDrone)

  fun addError(msg: String): World = copy(errors = errors + msg)

  companion object {
    /**
     * Builds the byte-identical starting world for the given seed.
     *
     * Hand-crafted layout with a mix of soil, rich soil, a small water pond, and grass border.
     */
    fun initial(seed: Long = WORLD_SEED): World {
      val rng = LinearCongruentialRandom(seed)
      val grid = Array(GRID_SIZE) { y -> Array(GRID_SIZE) { x -> initialTile(x, y, rng) } }
      val drone =
        Drone(x = 0, y = 0, facing = Direction.EAST, energy = 100, coins = 0)
      return World(
        tick = 0,
        tiles = grid.map { row -> row.toList() },
        drone = drone,
      )
    }

    private fun initialTile(x: Int, y: Int, rng: LinearCongruentialRandom): Tile {
      // Deterministic hand-tuned layout:
      // - grass on the outer border
      // - a 2x2 water pond at (3,3)..(4,4)
      // - rich soil clustered around the pond (within manhattan distance 2)
      // - soil everywhere else interior
      val isBorder = x == 0 || y == 0 || x == GRID_SIZE - 1 || y == GRID_SIZE - 1
      if (isBorder) return Tile(TileType.GRASS)
      val pondX = 3
      val pondY = 3
      if (x in pondX..(pondX + 1) && y in pondY..(pondY + 1)) return Tile(TileType.WATER)
      val dx = when {
        x < pondX -> pondX - x
        x > pondX + 1 -> x - (pondX + 1)
        else -> 0
      }
      val dy = when {
        y < pondY -> pondY - y
        y > pondY + 1 -> y - (pondY + 1)
        else -> 0
      }
      // Use rng so future tweaks can sprinkle random rich soil without breaking the pattern.
      rng.nextInt(100)
      return if (dx + dy <= 1) Tile(TileType.RICH_SOIL) else Tile(TileType.SOIL)
    }
  }
}

/**
 * Small deterministic LCG so the initial world never depends on JVM random impls or time.
 * Not cryptographic — just stable.
 */
class LinearCongruentialRandom(seed: Long) {
  private var state: Long = seed

  fun nextInt(bound: Int): Int {
    state = (state * 6364136223846793005L + 1442695040888963407L) and Long.MAX_VALUE
    return ((state ushr 32).toInt() and Int.MAX_VALUE) % bound
  }
}
