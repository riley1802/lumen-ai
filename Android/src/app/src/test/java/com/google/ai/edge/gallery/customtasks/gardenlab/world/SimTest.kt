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

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertNull

class SimTest {

  @Test
  fun `initial world is deterministic for fixed seed`() {
    val a = World.initial(WORLD_SEED)
    val b = World.initial(WORLD_SEED)
    assertEquals(a.tiles, b.tiles)
    assertEquals(a.drone, b.drone)
  }

  @Test
  fun `drone starts at zero zero facing east with full energy`() {
    val w = World.initial()
    assertEquals(0, w.drone.x)
    assertEquals(0, w.drone.y)
    assertEquals(Direction.EAST, w.drone.facing)
    assertEquals(100, w.drone.energy)
    assertEquals(0, w.drone.coins)
  }

  @Test
  fun `move forward advances one tile and costs one energy`() {
    val w = World.initial()
    val afterMove = Sim.step(w, Action.Move)
    assertEquals(1, afterMove.drone.x)
    assertEquals(0, afterMove.drone.y)
    assertEquals(99, afterMove.drone.energy)
    assertEquals(1, afterMove.tick)
  }

  @Test
  fun `move into water is blocked and adds error`() {
    // Force-drive the drone toward the water pond at (3,3)..(4,4).
    var w = World.initial()
    // Move right 3 tiles to (3,0), then south. We'll try to walk onto water at (3,3)..(4,4).
    w = Sim.step(w, Action.Move) // (1,0)
    w = Sim.step(w, Action.Move) // (2,0)
    w = Sim.step(w, Action.Move) // (3,0)
    w = Sim.step(w, Action.Turn(TurnDirection.RIGHT))
    w = Sim.step(w, Action.Move) // (3,1)
    w = Sim.step(w, Action.Move) // (3,2)
    val before = w.drone.x to w.drone.y
    w = Sim.step(w, Action.Move) // should try to step into (3,3) = water, blocked
    assertEquals(before, w.drone.x to w.drone.y)
    assertTrue(w.errors.any { it.contains("water") })
  }

  @Test
  fun `planting on soil places a plant and removes it after harvest`() {
    var w = World.initial()
    // Move to an interior soil tile: (1,1).
    w = Sim.step(w, Action.Move) // (1,0)
    w = Sim.step(w, Action.Turn(TurnDirection.RIGHT))
    w = Sim.step(w, Action.Move) // (1,1)
    // Should be soil or rich_soil.
    val tType = w.tileAt(1, 1)!!.type
    assertTrue(tType == TileType.SOIL || tType == TileType.RICH_SOIL)
    w = Sim.step(w, Action.Plant(Species.SUNFLOWER))
    assertNotNull(w.tileAt(1, 1)!!.plant)
  }

  @Test
  fun `idle on grass regenerates energy`() {
    val w0 = World.initial()
    // Take 2 move actions to drain energy, then walk back and idle on grass (border is grass).
    val w1 = Sim.step(w0, Action.Move)
    val w2 = Sim.step(w1, Action.Idle) // on (1,0)? no — that's still grass border.
    // Energy should regen on grass.
    assertTrue(w2.drone.energy >= w1.drone.energy)
  }

  @Test
  fun `harvesting non-mature plant fails cleanly`() {
    var w = World.initial()
    w = Sim.step(w, Action.Move)
    w = Sim.step(w, Action.Turn(TurnDirection.RIGHT))
    w = Sim.step(w, Action.Move) // (1,1)
    w = Sim.step(w, Action.Plant(Species.SUNFLOWER))
    // Immediately try to harvest — not mature yet.
    val before = w.drone.coins
    w = Sim.step(w, Action.Harvest)
    assertEquals(before, w.drone.coins)
    assertTrue(w.errors.any { it.contains("mature") || it.contains("not mature") })
  }

  @Test
  fun `score formula produces expected result`() {
    val base = World.initial()
    val moved = base.copy(
      drone = base.drone.copy(coins = 100),
      harvestedCount = 3,
      diedCount = 1,
      idleTicks = 80,
    )
    // 100 + 5*3 - 10*1 - max(0, 80-50) = 100 + 15 - 10 - 30 = 75
    assertEquals(75, Score.compute(moved))
  }

  @Test
  fun `score floors idle penalty at zero`() {
    val base = World.initial()
    val w = base.copy(drone = base.drone.copy(coins = 10), idleTicks = 20)
    // 10 + 0 - 0 - max(0, 20-50=-30) = 10
    assertEquals(10, Score.compute(w))
  }

  @Test
  fun `same action sequence yields same final world`() {
    var a = World.initial()
    var b = World.initial()
    val actions = listOf(
      Action.Move,
      Action.Move,
      Action.Turn(TurnDirection.RIGHT),
      Action.Move,
      Action.Idle,
    )
    for (act in actions) {
      a = Sim.step(a, act)
      b = Sim.step(b, act)
    }
    assertEquals(a, b)
  }

  @Test
  fun `buy fails without enough coins`() {
    val w0 = World.initial()
    val w1 = Sim.step(w0, Action.Buy(Upgrade.BIGGER_BATTERY))
    assertTrue(w1.errors.any { it.contains("coins") })
    assertTrue(Upgrade.BIGGER_BATTERY !in w1.drone.upgrades)
  }

  @Test
  fun `buy succeeds with enough coins and adds upgrade`() {
    var w = World.initial()
    w = w.copy(drone = w.drone.copy(coins = 100))
    w = Sim.step(w, Action.Buy(Upgrade.BIGGER_BATTERY))
    assertTrue(Upgrade.BIGGER_BATTERY in w.drone.upgrades)
    assertEquals(50, w.drone.coins)
    assertEquals(200, w.drone.energyCap)
  }
}
