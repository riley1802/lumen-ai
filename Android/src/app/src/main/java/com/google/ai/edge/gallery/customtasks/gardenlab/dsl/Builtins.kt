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

import com.google.ai.edge.gallery.customtasks.gardenlab.world.Action
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Direction
import com.google.ai.edge.gallery.customtasks.gardenlab.world.GRID_SIZE
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Species
import com.google.ai.edge.gallery.customtasks.gardenlab.world.TileType
import com.google.ai.edge.gallery.customtasks.gardenlab.world.TurnDirection
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Upgrade

/**
 * The ~12 drone primitives exposed to GardenScript, plus a couple of Pythonic helpers
 * (`len`, `range`, `print`).
 *
 * These are the *only* side-effect points. The interpreter itself is pure — anything that mutates
 * the sim world goes through [Interpreter.doAction].
 */
object Builtins {
  fun install(env: Environment) {
    // Drone primitives.
    env.define("move", Value.Builtin("move", ::moveFn))
    env.define("turn", Value.Builtin("turn", ::turnFn))
    env.define("scan", Value.Builtin("scan", ::scanFn))
    env.define("plant", Value.Builtin("plant", ::plantFn))
    env.define("water", Value.Builtin("water", ::waterFn))
    env.define("harvest", Value.Builtin("harvest", ::harvestFn))
    env.define("idle", Value.Builtin("idle", ::idleFn))
    env.define("pos", Value.Builtin("pos", ::posFn))
    env.define("facing", Value.Builtin("facing", ::facingFn))
    env.define("energy", Value.Builtin("energy", ::energyFn))
    env.define("coins", Value.Builtin("coins", ::coinsFn))
    env.define("inventory", Value.Builtin("inventory", ::inventoryFn))
    env.define("buy", Value.Builtin("buy", ::buyFn))

    // Python-ish helpers.
    env.define("len", Value.Builtin("len", ::lenFn))
    env.define("range", Value.Builtin("range", ::rangeFn))
    env.define("print", Value.Builtin("print", ::printFn))
  }

  // --- drone primitives ------------------------------------------------------

  private fun moveFn(args: List<Value>, interp: Interpreter): Value {
    val dir: Direction? = when (args.size) {
      0 -> interp.world.drone.facing
      1 -> {
        val a = args[0] as? Value.Str ?: throw ScriptRuntimeError("move: expected string", -1)
        Direction.parse(a.v) ?: throw ScriptRuntimeError("move: bad direction '${a.v}'", -1)
      }
      else -> throw ScriptRuntimeError("move: too many args", -1)
    }
    // If a direction was passed, turn first (no extra tick — we fold it in).
    val d = interp.world.drone
    if (dir != null && dir != d.facing) {
      // Cheap turn: rotate in-place without ticking. The interp's doAction is the official turn;
      // we use it so the energy cost is consistent.
      val turn = when (dir) {
        d.facing.turnLeft() -> TurnDirection.LEFT
        d.facing.turnRight() -> TurnDirection.RIGHT
        else -> TurnDirection.AROUND
      }
      interp.doAction(Action.Turn(turn), "turn $turn")
    }
    interp.doAction(Action.Move, "move ${interp.world.drone.facing}")
    return Value.None
  }

  private fun turnFn(args: List<Value>, interp: Interpreter): Value {
    val a = args.getOrNull(0) as? Value.Str ?: throw ScriptRuntimeError("turn: expected string", -1)
    val td = when (a.v.lowercase()) {
      "left", "l" -> TurnDirection.LEFT
      "right", "r" -> TurnDirection.RIGHT
      "around", "back", "u" -> TurnDirection.AROUND
      else -> throw ScriptRuntimeError("turn: bad direction '${a.v}'", -1)
    }
    interp.doAction(Action.Turn(td), "turn $td")
    return Value.None
  }

  private fun scanFn(args: List<Value>, interp: Interpreter): Value {
    // Returns a flat list of strings describing tiles in the 1x1 or 3x3 window.
    val d = interp.world.drone
    val range = if (Upgrade.SCANNER_PLUS in d.upgrades) 1 else 0
    val out = mutableListOf<Value>()
    for (dy in -range..range) {
      for (dx in -range..range) {
        val t = interp.world.tileAt(d.x + dx, d.y + dy)
        out += Value.Str(tileDescription(t))
      }
    }
    // Scan also costs a tick.
    interp.doAction(Action.Idle, "scan")
    return Value.Lst(out)
  }

  private fun tileDescription(t: com.google.ai.edge.gallery.customtasks.gardenlab.world.Tile?): String {
    if (t == null) return "oob"
    val base = when (t.type) {
      TileType.GRASS -> "grass"
      TileType.SOIL -> "soil"
      TileType.RICH_SOIL -> "rich_soil"
      TileType.WATER -> "water"
    }
    val p = t.plant ?: return base
    return "$base:${p.species.id}:${p.stage.name.lowercase()}"
  }

  private fun plantFn(args: List<Value>, interp: Interpreter): Value {
    val a = args.getOrNull(0) as? Value.Str
      ?: throw ScriptRuntimeError("plant: expected species string", -1)
    val species = Species.byId(a.v)
      ?: throw ScriptRuntimeError("plant: unknown species '${a.v}'", -1)
    interp.doAction(Action.Plant(species), "plant ${species.id}")
    return Value.None
  }

  private fun waterFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    interp.doAction(Action.Water, "water")
    return Value.None
  }

  private fun harvestFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    interp.doAction(Action.Harvest, "harvest")
    return Value.None
  }

  private fun idleFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    interp.doAction(Action.Idle, "idle")
    return Value.None
  }

  private fun posFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    val d = interp.world.drone
    return Value.Lst(mutableListOf(Value.Int(d.x), Value.Int(d.y)))
  }

  private fun facingFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    return Value.Str(interp.world.drone.facing.name.lowercase())
  }

  private fun energyFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    return Value.Int(interp.world.drone.energy)
  }

  private fun coinsFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    return Value.Int(interp.world.drone.coins)
  }

  private fun inventoryFn(@Suppress("UNUSED_PARAMETER") args: List<Value>, interp: Interpreter): Value {
    val out = mutableListOf<Value>()
    for (sp in Species.values()) {
      val count = interp.world.drone.inventory[sp] ?: 0
      out += Value.Lst(mutableListOf(Value.Str(sp.id), Value.Int(count)))
    }
    return Value.Lst(out)
  }

  private fun buyFn(args: List<Value>, interp: Interpreter): Value {
    val a = args.getOrNull(0) as? Value.Str
      ?: throw ScriptRuntimeError("buy: expected upgrade string", -1)
    val up = Upgrade.byId(a.v)
      ?: throw ScriptRuntimeError("buy: unknown upgrade '${a.v}'", -1)
    interp.doAction(Action.Buy(up), "buy ${up.id}")
    return Value.None
  }

  // --- python-ish helpers ----------------------------------------------------

  @Suppress("UNUSED_PARAMETER")
  private fun lenFn(args: List<Value>, interp: Interpreter): Value {
    val a = args.getOrNull(0) ?: throw ScriptRuntimeError("len: missing arg", -1)
    return when (a) {
      is Value.Lst -> Value.Int(a.items.size)
      is Value.Str -> Value.Int(a.v.length)
      else -> throw ScriptRuntimeError("len: bad arg", -1)
    }
  }

  @Suppress("UNUSED_PARAMETER")
  private fun rangeFn(args: List<Value>, interp: Interpreter): Value {
    fun asInt(v: Value): Int =
      (v as? Value.Int)?.v ?: throw ScriptRuntimeError("range: int arg expected", -1)
    val (start, end, step) = when (args.size) {
      1 -> Triple(0, asInt(args[0]), 1)
      2 -> Triple(asInt(args[0]), asInt(args[1]), 1)
      3 -> {
        val s = asInt(args[2])
        if (s == 0) throw ScriptRuntimeError("range: step cannot be 0", -1)
        Triple(asInt(args[0]), asInt(args[1]), s)
      }
      else -> throw ScriptRuntimeError("range: bad arg count", -1)
    }
    // Clamp to grid-ish sizes to avoid huge allocations; the execution budget provides a hard cap.
    val out = mutableListOf<Value>()
    var i = start
    val ascending = step > 0
    while ((ascending && i < end) || (!ascending && i > end)) {
      out += Value.Int(i)
      i += step
      if (out.size > GRID_SIZE * GRID_SIZE * 100) {
        throw ScriptRuntimeError("range: too large", -1)
      }
    }
    return Value.Lst(out)
  }

  private fun printFn(args: List<Value>, interp: Interpreter): Value {
    interp.logLines += args.joinToString(" ") { it.display() }
    return Value.None
  }
}
