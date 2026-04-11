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

/** The four plant species. Matches Tiny Garden for sprite reuse. */
enum class Species(
  val id: String,
  val waterIntervalTicks: Int,
  val growthTicks: Int,
  val sellPrice: Int,
  val preferredSoil: TileType,
) {
  SUNFLOWER(
    id = "sunflower",
    waterIntervalTicks = 40,
    growthTicks = 20,
    sellPrice = 5,
    preferredSoil = TileType.SOIL,
  ),
  DAISY(
    id = "daisy",
    waterIntervalTicks = 30,
    growthTicks = 25,
    sellPrice = 8,
    preferredSoil = TileType.SOIL,
  ),
  ROSE(
    id = "rose",
    waterIntervalTicks = 15,
    growthTicks = 30,
    sellPrice = 20,
    preferredSoil = TileType.RICH_SOIL,
  ),
  SPECIAL(
    id = "special",
    waterIntervalTicks = 20,
    growthTicks = 60,
    sellPrice = 80,
    preferredSoil = TileType.RICH_SOIL,
  );

  companion object {
    fun byId(id: String): Species? = values().firstOrNull { it.id == id.lowercase() }
  }
}

/** The five lifecycle stages of a plant. */
enum class GrowthStage {
  SEED,
  SPROUT,
  GROWING,
  BLOOMING,
  MATURE,
  WILTED,
  ;

  fun next(): GrowthStage =
    when (this) {
      SEED -> SPROUT
      SPROUT -> GROWING
      GROWING -> BLOOMING
      BLOOMING -> MATURE
      MATURE -> MATURE
      WILTED -> WILTED
    }
}

/**
 * A plant growing on a tile.
 *
 * @property species What kind of plant this is.
 * @property stage The current lifecycle stage.
 * @property plantedAtTick Tick at which the plant was placed.
 * @property lastWateredTick Tick at which the plant was last watered (starts = plantedAtTick).
 * @property lastAdvancedAtTick Tick at which the plant last advanced a stage.
 */
data class Plant(
  val species: Species,
  val stage: GrowthStage = GrowthStage.SEED,
  val plantedAtTick: Int,
  val lastWateredTick: Int,
  val lastAdvancedAtTick: Int,
) {
  val isMature: Boolean get() = stage == GrowthStage.MATURE
  val isDead: Boolean get() = stage == GrowthStage.WILTED
}
