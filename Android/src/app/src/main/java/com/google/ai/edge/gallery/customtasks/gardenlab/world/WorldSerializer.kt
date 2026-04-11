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
 * Tiny hand-rolled JSON serializer for [World] snapshots. Pure Kotlin, no dependencies.
 *
 * We avoid pulling in kotlinx.serialization here because the world/ package is supposed to stay
 * Android-free and dependency-light so it can move to :shared later. The output is regular JSON
 * the WebView can parse with `JSON.parse(...)`.
 */
object WorldSerializer {
  fun toJson(world: World): String {
    val sb = StringBuilder()
    sb.append('{')
    sb.append("\"tick\":").append(world.tick).append(',')
    sb.append("\"harvested\":").append(world.harvestedCount).append(',')
    sb.append("\"died\":").append(world.diedCount).append(',')
    sb.append("\"idleTicks\":").append(world.idleTicks).append(',')
    sb.append("\"drone\":").append(droneToJson(world.drone)).append(',')
    sb.append("\"tiles\":[")
    for (y in 0 until GRID_SIZE) {
      if (y > 0) sb.append(',')
      sb.append('[')
      for (x in 0 until GRID_SIZE) {
        if (x > 0) sb.append(',')
        sb.append(tileToJson(world.tiles[y][x]))
      }
      sb.append(']')
    }
    sb.append(']')
    sb.append('}')
    return sb.toString()
  }

  private fun droneToJson(d: Drone): String {
    val sb = StringBuilder()
    sb.append('{')
    sb.append("\"x\":").append(d.x).append(',')
    sb.append("\"y\":").append(d.y).append(',')
    sb.append("\"facing\":\"").append(d.facing.name.lowercase()).append('"').append(',')
    sb.append("\"energy\":").append(d.energy).append(',')
    sb.append("\"energyCap\":").append(d.energyCap).append(',')
    sb.append("\"coins\":").append(d.coins).append(',')
    sb.append("\"upgrades\":[")
    d.upgrades.forEachIndexed { i, u ->
      if (i > 0) sb.append(',')
      sb.append('"').append(u.id).append('"')
    }
    sb.append(']')
    sb.append('}')
    return sb.toString()
  }

  private fun tileToJson(t: Tile): String {
    val sb = StringBuilder()
    sb.append('{')
    sb.append("\"type\":\"").append(
      when (t.type) {
        TileType.GRASS -> "grass"
        TileType.SOIL -> "soil"
        TileType.RICH_SOIL -> "rich_soil"
        TileType.WATER -> "water"
      }
    ).append('"')
    t.plant?.let { p ->
      sb.append(',')
      sb.append("\"plant\":{")
      sb.append("\"species\":\"").append(p.species.id).append('"').append(',')
      sb.append("\"stage\":\"").append(p.stage.name.lowercase()).append('"')
      sb.append('}')
    }
    sb.append('}')
    return sb.toString()
  }

  /** Escape a string for JSON. */
  internal fun jsonEscape(s: String): String {
    val sb = StringBuilder()
    for (c in s) {
      when (c) {
        '\\' -> sb.append("\\\\")
        '"' -> sb.append("\\\"")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
      }
    }
    return sb.toString()
  }
}
