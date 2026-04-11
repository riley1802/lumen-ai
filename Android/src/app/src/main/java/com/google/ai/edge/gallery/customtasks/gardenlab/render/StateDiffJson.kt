/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.render

import com.google.ai.edge.gallery.customtasks.gardenlab.world.GRID_SIZE
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Tile
import com.google.ai.edge.gallery.customtasks.gardenlab.world.TileType
import com.google.ai.edge.gallery.customtasks.gardenlab.world.World

/**
 * Computes a minimal JSON payload describing what changed between two worlds.
 *
 * Posted to the WebView every 500 ms during live mode. The WebView patches its local render
 * state; no game rules live on the JS side. Doing this as a diff (rather than sending the whole
 * world every tick) keeps the JS bridge cheap when the drone is just moving around.
 */
object StateDiffJson {
  fun diff(prev: World?, next: World): String {
    val sb = StringBuilder()
    sb.append('{')
    sb.append("\"tick\":").append(next.tick).append(',')
    sb.append("\"drone\":").append(droneJson(next)).append(',')
    sb.append("\"score\":").append(score(next)).append(',')
    sb.append("\"tiles\":[")
    var first = true
    for (y in 0 until GRID_SIZE) {
      for (x in 0 until GRID_SIZE) {
        val a = prev?.tiles?.get(y)?.get(x)
        val b = next.tiles[y][x]
        if (a == null || !tileEq(a, b)) {
          if (!first) sb.append(',')
          first = false
          sb.append(tileEntry(x, y, b))
        }
      }
    }
    sb.append("],")
    val errs = next.errors
    sb.append("\"errors\":[")
    for ((i, e) in errs.withIndex()) {
      if (i > 0) sb.append(',')
      sb.append('"').append(jsonEscape(e)).append('"')
    }
    sb.append(']')
    sb.append('}')
    return sb.toString()
  }

  private fun tileEq(a: Tile, b: Tile): Boolean {
    if (a.type != b.type) return false
    val ap = a.plant
    val bp = b.plant
    if (ap == null && bp == null) return true
    if (ap == null || bp == null) return false
    return ap.species == bp.species && ap.stage == bp.stage
  }

  private fun tileEntry(x: Int, y: Int, t: Tile): String {
    val sb = StringBuilder()
    sb.append('{')
    sb.append("\"x\":").append(x).append(',')
    sb.append("\"y\":").append(y).append(',')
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

  private fun droneJson(w: World): String {
    val d = w.drone
    val sb = StringBuilder()
    sb.append('{')
    sb.append("\"x\":").append(d.x).append(',')
    sb.append("\"y\":").append(d.y).append(',')
    sb.append("\"facing\":\"").append(d.facing.name.lowercase()).append('"').append(',')
    sb.append("\"energy\":").append(d.energy).append(',')
    sb.append("\"energyCap\":").append(d.energyCap).append(',')
    sb.append("\"coins\":").append(d.coins)
    sb.append('}')
    return sb.toString()
  }

  private fun score(w: World): Int =
    com.google.ai.edge.gallery.customtasks.gardenlab.world.Score.compute(w)

  private fun jsonEscape(s: String): String {
    val sb = StringBuilder()
    for (c in s) when (c) {
      '\\' -> sb.append("\\\\")
      '"' -> sb.append("\\\"")
      '\n' -> sb.append("\\n")
      else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
    }
    return sb.toString()
  }
}
