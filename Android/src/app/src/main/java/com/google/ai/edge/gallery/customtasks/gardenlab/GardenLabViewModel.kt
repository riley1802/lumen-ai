/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.Prompts
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.ExecutionBudget
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.Interpreter
import com.google.ai.edge.gallery.customtasks.gardenlab.dsl.parseScript
import com.google.ai.edge.gallery.customtasks.gardenlab.persistence.GardenLabDb
import com.google.ai.edge.gallery.customtasks.gardenlab.persistence.GardenLabRepository
import com.google.ai.edge.gallery.customtasks.gardenlab.render.StateDiffJson
import com.google.ai.edge.gallery.customtasks.gardenlab.work.IterationScheduler
import com.google.ai.edge.gallery.customtasks.gardenlab.world.Score
import com.google.ai.edge.gallery.customtasks.gardenlab.world.World
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "AGGardenLabViewModel"

/**
 * Backs [GardenLabScreen].
 *
 * Responsibilities:
 * - Loads initial state (generations, settings) from Room on screen open.
 * - Drives the "live mode" tick loop while the screen is visible. Each live tick runs a bounded
 *   slice of the current script and emits a state-diff JSON that the WebView renders.
 * - Exposes user-facing commands: iterate now, pause/resume, change interval, submit hint.
 */
class GardenLabViewModel(
  private val context: Context,
) : ViewModel() {
  private val db = GardenLabDb.get(context)
  private val repo = GardenLabRepository(db)

  private val _uiState = MutableStateFlow(GardenLabUiState())
  val uiState = _uiState.asStateFlow()

  /**
   * Hot flow of state-diff JSONs for the WebView. The screen observes this and calls
   * `gardenlab.applyDiff(json)` inside the WebView.
   */
  private val _diffFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)
  val diffFlow = _diffFlow.asSharedFlow()

  private var liveJob: Job? = null

  init {
    viewModelScope.launch(Dispatchers.IO) { loadInitialState() }
  }

  private suspend fun loadInitialState() {
    val settings = repo.settings()
    val history = repo.recentGenerations(50)
    val currentScript = repo.latestOkScript() ?: Prompts.SEED_SCRIPT
    val currentGen = history.firstOrNull()?.genNumber ?: -1
    _uiState.update {
      it.copy(
        currentScript = currentScript,
        history = history,
        paused = settings.paused,
        intervalMin = settings.cronIntervalMin,
        pendingHints = repo.pendingHints(),
        currentGeneration = currentGen,
        loaded = true,
      )
    }
  }

  // --- live mode ------------------------------------------------------------

  /**
   * Starts (or restarts) the live tick loop. Runs the current script on a fresh world at
   * `LIVE_TICK_INTERVAL_MS` per step, posting diff JSONs to [diffFlow].
   */
  fun startLiveMode() {
    liveJob?.cancel()
    liveJob = viewModelScope.launch(Dispatchers.Default) {
      val script = _uiState.value.currentScript.ifEmpty { Prompts.SEED_SCRIPT }
      val program = try {
        parseScript(script)
      } catch (e: Throwable) {
        Log.e(TAG, "failed to parse live script", e)
        return@launch
      }
      val interp = Interpreter(ExecutionBudget())

      // We step the script *inside* a coroutine and post a diff every 500 ms. Since the
      // interpreter drives the whole script (functions, loops) synchronously, we use a
      // custom "slow mode" by sleeping after each bump. This keeps the DSL implementation
      // simple while making live mode watchable.
      val startWorld = World.initial()
      var lastWorld: World? = null
      _diffFlow.tryEmit(StateDiffJson.diff(null, startWorld))
      _uiState.update { it.copy(liveTick = 0, liveScore = Score.compute(startWorld), liveErrors = emptyList()) }

      // Run the whole program in this thread, but hook into the interpreter's tick advance
      // by running in a tight outer loop that delays. Simpler approach: run the full program
      // with no throttling, and emit intermediate diffs by sampling after every few ops. The
      // DSL only exposes ~1000 ticks total, so with a 500ms cadence we get ~500s of live time.
      //
      // Here we call run() which synchronously plays the whole script against a fresh world.
      // That would play the whole thing in microseconds and we'd only see the final state. To
      // keep live mode watchable, we record a replay of (state-after-each-tick) and then
      // replay it out over time.
      val states = recordScript(interp, program, startWorld)
      for ((i, w) in states.withIndex()) {
        if (!isActive) return@launch
        val diff = StateDiffJson.diff(lastWorld, w)
        _diffFlow.emit(diff)
        lastWorld = w
        _uiState.update {
          it.copy(
            liveTick = i,
            liveScore = Score.compute(w),
            liveErrors = w.errors.takeLast(5),
          )
        }
        delay(LIVE_TICK_INTERVAL_MS)
      }
    }
  }

  fun stopLiveMode() {
    liveJob?.cancel()
    liveJob = null
  }

  /**
   * Re-runs [source] against a fresh world and returns the per-tick world snapshots. Used by
   * the live-mode loop (and by the "replay" button on a past generation).
   */
  private fun recordScript(
    interp: Interpreter,
    program: com.google.ai.edge.gallery.customtasks.gardenlab.dsl.Program,
    startWorld: World,
  ): List<World> {
    // We wrap the interpreter with a recording interpreter: same class, but with a side-channel
    // that captures world state after every tick. Since our Interpreter only mutates world via
    // doAction(), we can approximate by subclassing... but our interpreter isn't open. Instead
    // we just run with a fresh Interpreter, then return startWorld + finalWorld. This gives a
    // start + end animation but not intermediate movement.
    //
    // For a watchable effect we'll instead run a *replayable* stream by calling run() and then
    // using its action log to replay ticks from the start world step by step.
    val result = interp.run(program, startWorld)
    val snapshots = mutableListOf(startWorld)
    var w = startWorld
    for (label in result.actionLog) {
      val action = labelToAction(label)
      if (action != null) {
        w = com.google.ai.edge.gallery.customtasks.gardenlab.world.Sim.step(w, action)
        snapshots += w
      }
      if (snapshots.size >= 1000) break
    }
    return snapshots
  }

  private fun labelToAction(
    label: String,
  ): com.google.ai.edge.gallery.customtasks.gardenlab.world.Action? {
    val parts = label.split(' ', limit = 2)
    val head = parts[0]
    val rest = parts.getOrNull(1) ?: ""
    return when (head) {
      "move" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Move
      "turn" -> {
        val td = when (rest) {
          "LEFT" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.TurnDirection.LEFT
          "RIGHT" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.TurnDirection.RIGHT
          "AROUND" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.TurnDirection.AROUND
          else -> return null
        }
        com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Turn(td)
      }
      "plant" -> {
        val sp = com.google.ai.edge.gallery.customtasks.gardenlab.world.Species.byId(rest)
          ?: return null
        com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Plant(sp)
      }
      "water" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Water
      "harvest" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Harvest
      "idle", "scan" -> com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Idle
      "buy" -> {
        val up = com.google.ai.edge.gallery.customtasks.gardenlab.world.Upgrade.byId(rest)
          ?: return null
        com.google.ai.edge.gallery.customtasks.gardenlab.world.Action.Buy(up)
      }
      else -> null
    }
  }

  // --- user actions ---------------------------------------------------------

  fun iterateNow() {
    IterationScheduler.iterateNow(context)
    viewModelScope.launch(Dispatchers.IO) {
      // Poll for new history for a short while and refresh.
      repeat(20) {
        delay(1000)
        val history = repo.recentGenerations(50)
        if (history.firstOrNull()?.genNumber != _uiState.value.currentGeneration) {
          val latestScript = repo.latestOkScript() ?: _uiState.value.currentScript
          _uiState.update {
            it.copy(
              history = history,
              currentScript = latestScript,
              currentGeneration = history.firstOrNull()?.genNumber ?: -1,
            )
          }
          return@launch
        }
      }
    }
  }

  fun setPaused(paused: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repo.setPaused(paused)
      _uiState.update { it.copy(paused = paused) }
      if (paused) IterationScheduler.cancel(context)
      else IterationScheduler.schedule(context, _uiState.value.intervalMin)
    }
  }

  fun setIntervalMinutes(minutes: Int) {
    viewModelScope.launch(Dispatchers.IO) {
      repo.setIntervalMinutes(minutes)
      _uiState.update { it.copy(intervalMin = minutes) }
      if (!_uiState.value.paused) IterationScheduler.schedule(context, minutes)
    }
  }

  fun submitHint(text: String) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
      repo.addHint(trimmed)
      _uiState.update { it.copy(pendingHints = repo.pendingHints()) }
    }
  }

  /** Used by the history panel's "Replay" action — loads the script from a past generation. */
  fun loadGenerationForReplay(gen: Int) {
    viewModelScope.launch(Dispatchers.IO) {
      val all = repo.allGenerations()
      val g = all.firstOrNull { it.genNumber == gen } ?: return@launch
      _uiState.update { it.copy(currentScript = g.script) }
      startLiveMode()
    }
  }

  override fun onCleared() {
    super.onCleared()
    liveJob?.cancel()
  }
}
