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
 * The deterministic sim core.
 *
 * [step] applies an action to a world and returns a new world. Same inputs always produce the same
 * output. No Android, no clocks, no randomness beyond what was baked into the initial world.
 */
object Sim {
  /** How much energy an action costs. Idle is free. Failed actions still consume a tick but no energy. */
  private const val ENERGY_COST = 1

  /** Advance one tick, applying [action] to the drone. */
  fun step(world: World, action: Action): World {
    // Apply the action, get intermediate world.
    val afterAction =
      when (action) {
        is Action.Move -> doMove(world)
        is Action.Turn -> doTurn(world, action.dir)
        is Action.Plant -> doPlant(world, action.species)
        is Action.Water -> doWater(world)
        is Action.Harvest -> doHarvest(world)
        is Action.Idle -> doIdle(world)
        is Action.Buy -> doBuy(world, action.upgrade)
      }
    // Advance plant lifecycles + tick clock.
    return advanceWorld(afterAction)
  }

  // --- actions ---------------------------------------------------------------

  private fun doMove(world: World): World {
    val d = world.drone
    if (d.energy <= 0) return world.addError("dead: no energy to move")
    val nx = d.x + d.facing.dx
    val ny = d.y + d.facing.dy
    val target = world.tileAt(nx, ny)
      ?: return world.addError("move blocked: out of bounds")
    if (target.type == TileType.WATER) return world.addError("move blocked: water")
    return world.withDrone(d.copy(x = nx, y = ny, energy = d.energy - ENERGY_COST))
  }

  private fun doTurn(world: World, dir: TurnDirection): World {
    val d = world.drone
    if (d.energy <= 0) return world.addError("dead: no energy to turn")
    val newFacing = when (dir) {
      TurnDirection.LEFT -> d.facing.turnLeft()
      TurnDirection.RIGHT -> d.facing.turnRight()
      TurnDirection.AROUND -> d.facing.turnRight().turnRight()
    }
    return world.withDrone(d.copy(facing = newFacing, energy = d.energy - ENERGY_COST))
  }

  private fun doPlant(world: World, species: Species): World {
    val d = world.drone
    if (d.energy <= 0) return world.addError("dead: no energy to plant")
    val here = world.tileAt(d.x, d.y) ?: return world.addError("plant: off-grid")
    if (here.type != TileType.SOIL && here.type != TileType.RICH_SOIL) {
      return world.addError("plant: not soil")
    }
    if (here.plant != null) return world.addError("plant: already occupied")
    val plant = Plant(
      species = species,
      plantedAtTick = world.tick,
      lastWateredTick = world.tick,
      lastAdvancedAtTick = world.tick,
    )
    return world
      .withTile(d.x, d.y, here.copy(plant = plant))
      .withDrone(d.copy(energy = d.energy - ENERGY_COST))
  }

  private fun doWater(world: World): World {
    val d = world.drone
    if (d.energy <= 0) return world.addError("dead: no energy to water")
    val tiles = mutableListOf(d.x to d.y)
    if (Upgrade.AUTO_WATER in d.upgrades) {
      tiles += (d.x + 1) to d.y
      tiles += (d.x - 1) to d.y
      tiles += d.x to (d.y + 1)
      tiles += d.x to (d.y - 1)
    }
    var w = world
    for ((tx, ty) in tiles) {
      val t = w.tileAt(tx, ty) ?: continue
      val p = t.plant ?: continue
      w = w.withTile(tx, ty, t.copy(plant = p.copy(lastWateredTick = world.tick)))
    }
    return w.withDrone(d.copy(energy = d.energy - ENERGY_COST))
  }

  private fun doHarvest(world: World): World {
    val d = world.drone
    if (d.energy <= 0) return world.addError("dead: no energy to harvest")
    val here = world.tileAt(d.x, d.y) ?: return world.addError("harvest: off-grid")
    val plant = here.plant ?: return world.addError("harvest: nothing here")
    if (!plant.isMature) return world.addError("harvest: not mature")
    val newInv = d.inventory.toMutableMap()
    newInv[plant.species] = (newInv[plant.species] ?: 0) + 1
    return world
      .withTile(d.x, d.y, here.copy(plant = null))
      .withDrone(
        d.copy(
          energy = d.energy - ENERGY_COST,
          coins = d.coins + plant.species.sellPrice,
          inventory = newInv,
        )
      )
      .copy(harvestedCount = world.harvestedCount + 1)
  }

  private fun doIdle(world: World): World {
    val d = world.drone
    val here = world.tileAt(d.x, d.y)
    // Regen +1 on grass.
    val newEnergy = if (here?.type == TileType.GRASS) {
      (d.energy + 1).coerceAtMost(d.energyCap)
    } else {
      d.energy
    }
    return world
      .withDrone(d.copy(energy = newEnergy))
      .copy(idleTicks = world.idleTicks + 1)
  }

  private fun doBuy(world: World, upgrade: Upgrade): World {
    val d = world.drone
    if (upgrade in d.upgrades) return world.addError("buy: already owned")
    if (d.coins < upgrade.cost) return world.addError("buy: not enough coins")
    return world.withDrone(
      d.copy(
        coins = d.coins - upgrade.cost,
        upgrades = d.upgrades + upgrade,
      )
    )
  }

  // --- world tick ------------------------------------------------------------

  private fun advanceWorld(world: World): World {
    val tick = world.tick + 1
    // Advance each plant.
    var newDiedCount = world.diedCount
    val newTiles = world.tiles.map { row ->
      row.map { tile ->
        val p = tile.plant ?: return@map tile
        val since = tick - p.lastWateredTick
        if (since > p.species.waterIntervalTicks && !p.isDead) {
          // Wilts -> dies.
          newDiedCount += 1
          tile.copy(plant = null)
        } else if (
          !p.isMature &&
          !p.isDead &&
          (tick - p.lastAdvancedAtTick) >= p.species.growthTicks
        ) {
          tile.copy(
            plant = p.copy(stage = p.stage.next(), lastAdvancedAtTick = tick),
          )
        } else {
          tile
        }
      }
    }
    return world.copy(tick = tick, tiles = newTiles, diedCount = newDiedCount)
  }
}
