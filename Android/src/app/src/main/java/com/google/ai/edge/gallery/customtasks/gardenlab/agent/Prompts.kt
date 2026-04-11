/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.agent

import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.RunResult
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Score
import com.google.ai.edge.gallery.customtasks.gardenlab.world.World

/**
 * Builds the per-iteration LLM prompt for Garden Lab.
 *
 * The model gets a fixed system prompt + a DSL primer + the current script + a short run summary
 * + the last ~10 generation scores + any pending user hints. It answers in a strict
 * `<critique>...</critique><script>...</script>` format which [ResponseParser] extracts.
 */
object Prompts {
  const val SYSTEM_PROMPT =
    """You are an AI gardener running inside "Garden Lab", a tiny auto-farming game.

On every iteration you are shown:
  1. your current GardenScript program
  2. the objective score it got on the last run, plus a short summary
  3. the score curve of your last 10 iterations
  4. optional hints from the human spectator

Your job: rewrite the GardenScript so it scores **strictly higher** on the next run.

Rules:
- Output MUST end with exactly these tags, in this order:
    <critique>one-paragraph self-critique of the previous script</critique>
    <script>
    ...the full replacement script...
    </script>
- Do not emit anything after `</script>`.
- Keep the script self-contained: no imports, no `from`, no classes.
- Always define `def main():` — it is called automatically at the top of the run.
- The sim runs for at most 1000 ticks or 100000 AST visits. Plan for that budget.
- The world is regenerated from a fixed seed every iteration, so improvements are measurable."""

  const val DSL_PRIMER =
    """GardenScript reference (tiny Python subset):

KEYWORDS: def, if, elif, else, while, for, in, return, True, False, None, and, or, not, break, continue, pass
TYPES:   int, bool, string, list. No floats, no dicts, no classes, no imports.
OPERATORS: + - * / % == != < > <= >= and or not

DRONE BUILTINS (each one consumes 1 tick and 1 energy unless noted):
  move(dir?)        move one tile; dir = "n"|"e"|"s"|"w"; default = current facing
  turn(dir)         rotate; dir = "left"|"right"|"around"
  scan()            returns list of tile descriptors around the drone (1x1, or 3x3 with scanner_plus)
  plant(species)    species = "sunflower"|"daisy"|"rose"|"special" (needs rich soil)
  water()           waters current tile; water spreads with auto_water upgrade
  harvest()         harvests mature plant on current tile -> coins + inventory
  idle()            idle 1 tick; regenerates 1 energy if on grass
  pos()             returns [x, y]
  facing()          returns "north"|"east"|"south"|"west"
  energy()          returns int 0..energy_cap
  coins()           returns int
  inventory()       returns list of [species, count]
  buy(upgrade)      upgrade = "bigger_battery" (50c) | "scanner_plus" (80c) | "auto_water" (120c)

PYTHON HELPERS: len(x), range(n|a,b|a,b,step), print(...)

SCORE: coins + 5*plants_harvested - 10*plants_died - max(0, idle_ticks - 50)

WORLD: 8x8 grid. Border is grass (safe, regens energy). Interior has soil and a pond of rich soil
around a 2x2 water patch at (3..4, 3..4). You cannot step on water. Roses and special plants need
rich soil. Sunflowers and daisies accept plain soil."""

  /** Builds the full per-iteration prompt string. */
  fun buildIterationPrompt(
    currentScript: String,
    lastResult: RunResult?,
    scoreHistory: List<Pair<Int, Int>>,
    pendingHints: List<String>,
  ): String {
    val sb = StringBuilder()
    sb.append(SYSTEM_PROMPT).append("\n\n")
    sb.append(DSL_PRIMER).append("\n\n")
    sb.append("=== CURRENT SCRIPT ===\n")
    sb.append(currentScript.trimEnd()).append("\n\n")
    sb.append("=== LAST RUN SUMMARY ===\n")
    if (lastResult == null) {
      sb.append("(no runs yet — this is generation 0)\n\n")
    } else {
      sb.append(runSummary(lastResult)).append("\n\n")
    }
    sb.append("=== SCORE HISTORY (last ${scoreHistory.size}) ===\n")
    if (scoreHistory.isEmpty()) sb.append("(empty)\n")
    for ((gen, score) in scoreHistory) {
      sb.append("  gen $gen: $score\n")
    }
    sb.append('\n')
    if (pendingHints.isNotEmpty()) {
      sb.append("=== USER HINTS ===\n")
      for (h in pendingHints) sb.append("  - ").append(h).append('\n')
      sb.append("Consider these hints but do not blindly obey — prefer what raises the score.\n\n")
    }
    sb.append("Now output <critique>...</critique><script>...</script>.")
    return sb.toString()
  }

  /** One-line/one-block summary of a [RunResult] suitable for the prompt. */
  fun runSummary(r: RunResult): String {
    val w = r.finalWorld
    val score = Score.compute(w)
    val sb = StringBuilder()
    sb.append("score = $score\n")
    sb.append("coins = ${w.drone.coins}, harvested = ${w.harvestedCount}, died = ${w.diedCount}\n")
    sb.append("idle_ticks = ${w.idleTicks}, final_energy = ${w.drone.energy}\n")
    sb.append("sim_ticks = ${r.ticks}, ast_visits = ${r.visits}\n")
    if (r.error != null) sb.append("error: ${r.error}\n")
    val errs = w.errors.takeLast(5)
    if (errs.isNotEmpty()) {
      sb.append("last sim errors:\n")
      for (e in errs) sb.append("  - ").append(e).append('\n')
    }
    // Action histogram, not the whole log.
    val histo = r.actionLog.groupingBy { it.substringBefore(' ') }.eachCount()
    if (histo.isNotEmpty()) {
      sb.append("actions: ")
      sb.append(histo.entries.joinToString(", ") { "${it.key}=${it.value}" })
      sb.append('\n')
    }
    return sb.toString()
  }

  /** Initial seed script (Generation 0), hand-written to give the model a working baseline. */
  const val SEED_SCRIPT =
    """# Generation 0 seed script: naive spiral farmer.
#
# Walks the interior of the grid in a spiral, planting sunflowers (cheap, forgiving)
# on every soil tile and occasionally watering + harvesting. Meant to be *beaten*,
# not admired.

def safe_walk(dir):
    if energy() < 2:
        idle()
        return
    move(dir)

def tend():
    # Water the current tile if there's a plant, else try to plant one.
    scan_result = scan()
    # scan() returns at least the current tile as the first entry.
    here = scan_result[0]
    if here == "soil" or here == "rich_soil":
        plant("sunflower")
    else:
        water()
    # Try harvesting in case something's already mature.
    harvest()

def sweep_row(dir):
    i = 0
    while i < 6:
        tend()
        safe_walk(dir)
        i = i + 1
    tend()

def main():
    turn("right")  # face east
    row = 0
    while row < 6:
        sweep_row("east")
        turn("right")
        safe_walk("south")
        turn("right")
        sweep_row("west")
        turn("left")
        safe_walk("south")
        turn("left")
        row = row + 2
    # Parking lap: sit on grass to regen if we have leftover energy budget.
    while energy() < 10:
        idle()
"""
}
