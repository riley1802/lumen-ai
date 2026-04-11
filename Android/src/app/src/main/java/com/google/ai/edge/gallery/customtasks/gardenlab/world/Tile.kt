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

/** The kinds of ground a tile can be. */
enum class TileType {
  GRASS,
  SOIL,
  RICH_SOIL,
  WATER,
}

/** A single square on the 8x8 grid. */
data class Tile(
  val type: TileType,
  /** Null if there's no plant on this tile. */
  val plant: Plant? = null,
)
