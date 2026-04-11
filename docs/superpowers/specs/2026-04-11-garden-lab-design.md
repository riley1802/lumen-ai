# Garden Lab — Design Spec

## Context

Lumen already ships a **Tiny Garden** task on Android: a 3×3 pixel-art plant grid where the on-device LLM uses tool calls (`plantSeed` / `waterPlots` / `harvestPlots`) to react to user instructions. The user types or speaks commands, the model picks tools, the WebView animates the plants. It's reactive — the AI is a *commentator and helper*, not a player.

The user wants a sibling task — **Garden Lab** — that flips the relationship: the AI is the *autonomous player*, and the user is the spectator who watches it learn.

The mechanic, inspired by [*The Farmer Was Replaced*](https://store.steampowered.com/app/2060160/The_Farmer_Was_Replaced/) on Steam, is: an on-device LLM writes scripts in a custom Python-like DSL to control a drone in a Tiny-Garden-styled grid world. A WorkManager periodic worker wakes the model on a user-chosen schedule (default 30 min). Each wake-up, the model runs its current script in a deterministic Kotlin simulation, sees the objective score, critiques itself, and rewrites the code. Generations are saved. Over hours and days the user watches a learning curve climb on a graph, opens the screen any time to see the current drone running live in a WebView (matching Tiny Garden's exact visual stack), and can drop hints into the chat input that the agent considers next iteration.

The intended outcome: a feature that lets you literally *watch your phone's local AI learn to farm*, framed as a Tiny-Garden-flavored idle game where the protagonist is the model itself.

## Goals

- New `CustomTask` plugin under `customtasks/gardenlab/` that mirrors `customtasks/tinygarden/` in package layout, code style, and UI flow.
- Deterministic, headless **Kotlin simulation** of an 8×8 drone-on-grid farm with Tiny Garden's 4 plant species, per-species growth needs, a simple coin economy, and 2–3 tech unlocks the agent must discover and budget for.
- Custom Python-like **DSL** (lexer + parser + tree-walking interpreter) in pure Kotlin, ~12 drone primitives, full control flow, no imports, no I/O — sandboxed by construction.
- **Agent iteration loop**: run current script → compute objective score → prompt model with score + run summary + history → parse new script → validate → save Generation row.
- **WorkManager periodic worker** mirroring [PhoneDataPeriodicWorker](Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataPeriodicWorker.kt). Configurable interval (15 min minimum from WorkManager, default 30 min).
- **Live mode** when the screen is open: WebView renders the **current (latest) script** running on a **fresh world** in real time (~500 ms / tick = 1 in-game second), reusing the existing Tiny Garden sprite atlas, bitmap font, and sound effects. The drone animates the moment the screen opens. If the script finishes (1 000 ticks) or the screen closes, the live run ends; reopening the screen starts the latest script over from tick 0.
- **Progression while the app is closed** is captured by the **agent's iteration history**, not by a long-running world. While the app is closed/swiped out, the cron worker fires on its schedule, runs one full iteration each time (run latest script on a fresh world → score → rewrite → save Generation row), and goes back to sleep. When you reopen the app, you see N new bars on the score graph and (usually) a better current script — that's the "progression for the length of time the app was closed for." No persistent live-world simulation, no catch-up replay, no daemon. The world is regenerated from a fixed seed every iteration so scores stay apples-to-apples across generations.
- **Locked to a single model**: `Gemma-4-E4B-it` (`litert-community/gemma-4-E4B-it-litert-lm`, `gemma-4-E4B-it.litertlm`), as defined in [model_allowlists/1_0_11.json:39](Android/src/app/src/main/assets/model_allowlists/1_0_11.json#L39). 32K context, multimodal-capable, runs on-device via LiteRT-LM. **No model picker** for Garden Lab — the task config exposes only this one model so the agent's behavior, prompt budget, and learning curve are reproducible across runs. If the model isn't downloaded yet, the screen surfaces a "Download Gemma-4-E4B-it" CTA before letting the user start.
- Compose UI **mirrors Tiny Garden's screen flow**: top bar with model + generation number, WebView in the middle, agent history / score curve / critique feed panel, action bar + Tiny Garden's `TextAndVoiceInput` row at the bottom.
- User text/voice hints are saved as "user suggestions" and injected into the next iteration's prompt — the agent considers them but isn't forced to obey.
- Action bar: `[▶ Iterate Now]  [⏸ Pause/Resume]  [Interval: 30m ▾]`.
- Generation history is scrollable; tapping a past generation loads its script + critique into the side panel and offers a `[Replay]` button that re-runs that script on the WebView.

## Non-goals

- Multi-drone support (single drone in v1).
- Full *Farmer Was Replaced* parity (no maze, no trees, no complex crop interactions, no auto-buying, no maze-solving).
- Desktop port (Android-only in v1, but `world/`, `dsl/`, and `agent/` packages are written as pure Kotlin with zero Android imports so they can move to `:shared` later).
- LLM-as-judge / self-grading: score is purely objective from the sim. Critique is a saved free-text artifact, never a number.
- Real-time multiplayer, sharing, or cloud sync.
- Modifying or replacing the existing Tiny Garden task. Garden Lab is a sibling, not a successor.

## Architecture

### Module layout

A new `customtasks/gardenlab/` package under `:app`, sibling to `customtasks/tinygarden/`. The deterministic core (`world/`, `dsl/`, `agent/`) has zero Android imports — pure Kotlin, fully testable on the JVM.

```
Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/gardenlab/
├── GardenLabTask.kt              CustomTask wrapper, registers BuiltInTaskId.LLM_GARDEN_LAB
├── GardenLabScreen.kt            Compose UI, mirrors TinyGardenScreen layout
├── GardenLabViewModel.kt         StateFlow<GardenLabUiState>, live tick driver, scheduler control
├── GardenLabUiState.kt           UI state data class
├── world/                        Pure Kotlin, JVM-testable
│   ├── World.kt, Tile.kt, Plant.kt, Drone.kt, Action.kt
│   ├── Sim.kt                    step(world, action) -> world  (deterministic)
│   ├── Score.kt                  scoring rules
│   └── WorldSerializer.kt        JSON for persistence + state diffs
├── dsl/                          Pure Kotlin, JVM-testable
│   ├── Token.kt, Lexer.kt
│   ├── Ast.kt, Parser.kt
│   ├── Interpreter.kt            tree-walking evaluator
│   ├── Builtins.kt               drone primitives bound to Sim actions
│   ├── ExecutionBudget.kt        max instructions / max ticks per run
│   └── Errors.kt
├── agent/                        Pure Kotlin, JVM-testable
│   ├── AgentLoop.kt              one iteration, end to end
│   ├── Prompts.kt                system prompt + DSL primer + per-iteration template
│   ├── ResponseParser.kt         extracts <critique>...</critique><script>...</script>
│   └── ScriptValidator.kt        parses + dry-runs new script before saving
├── persistence/
│   ├── GardenLabDb.kt            Room database
│   ├── GenerationEntity.kt, GenerationDao.kt
│   └── SettingsEntity.kt, SettingsDao.kt
├── work/
│   ├── GardenLabPeriodicWorker.kt    CoroutineWorker, mirrors PhoneDataPeriodicWorker
│   └── IterationScheduler.kt         enqueue / cancel / reschedule unique periodic work
└── render/
    └── StateDiffJson.kt          serializes per-tick deltas for the WebView bridge

Android/src/app/src/main/assets/gardenlab/
├── index.html
├── gardenlab.js                  rendering only, no game logic
└── style.css

(sprite atlas + bitmap font + sounds are reused from assets/tinygarden/
 via the WebViewAssetLoader path mapping)
```

### Files to modify

- [Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/Tasks.kt](Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/Tasks.kt) — add `BuiltInTaskId.LLM_GARDEN_LAB`.
- [Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt](Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt) — register `GardenLabTask` in the `Set<CustomTask>` binding, add `GardenLabDb` singleton, add `GardenLabViewModel` factory.

## The world

8×8 grid, single drone.

- **Tile types**: `Grass`, `Soil`, `RichSoil`, `Water`, `Plant(species, growthStage, lastWatered)`.
- **Drone state**: `position: (x, y)`, `facing: N|E|S|W`, `energy: Int (0–100)`, `coins: Int`, `inventory: Map<Species, Int>`.
- **Plant species** (the same 4 from Tiny Garden, for visual continuity): `sunflower`, `daisy`, `rose`, `special`.
- **Per-species needs**: each species has `(waterIntervalTicks, sellPrice, growthTicks, soilType)`. e.g., sunflowers tolerate dry soil and sell cheap; roses need RichSoil and frequent water but sell well; `special` is rare, slow, valuable.
- **Plant lifecycle**: 5 growth stages (Seed → Sprout → Growing → Blooming → Mature). Advances one stage per `growthTicks` if `lastWatered` is within `waterIntervalTicks`. Otherwise wilts and eventually dies.
- **Energy**: every drone action costs 1 energy. Recharges at +1/tick if drone is on `Grass` and idle. Drone "dies" (script halts) at 0 energy.
- **Coins**: harvesting a Mature plant adds `sellPrice` coins to the drone.
- **Tech unlocks** (3 in v1, bought with coins via `buy("upgrade")` primitive):
  - `bigger_battery` — energy cap 100 → 200
  - `scanner_plus` — `scan()` returns 3×3 area instead of 1 tile
  - `auto_water` — water spreads to 4 neighbors

`Sim.step(world, action) -> world` is a pure function. Same `(world, seed)` always produces the same output. This is non-negotiable — it's what makes the agent's iteration loop reproducible and what makes "replay any past generation" trivial.

**Each iteration starts from a fresh world** generated by `World.initial(seed)`. The seed is fixed (constant across all iterations and across reinstalls), so generation 47's `(coins=412, plants_harvested=23)` is directly comparable to generation 1's `(coins=80, plants_harvested=4)` — both ran on byte-identical starting conditions. There is **no persistent world state** between iterations or between live-mode sessions.

## GardenScript (the DSL)

Python-like, deliberately small.

- **Keywords**: `def`, `if`, `elif`, `else`, `while`, `for`, `in`, `return`, `True`, `False`, `None`, `and`, `or`, `not`.
- **Types**: int, bool, string, list, function. No floats, classes, exceptions, imports, or string methods.
- **Operators**: `+ - * / % == != < > <= >= and or not`.
- **Builtins**: `move(dir)`, `turn(dir)`, `scan()`, `plant(species)`, `water()`, `harvest()`, `pos()`, `facing()`, `energy()`, `coins()`, `inventory()`, `buy(upgrade)`, `len(x)`, `range(n)`.
- **Execution budget**: max 100 000 AST node visits per run, max 1 000 sim ticks per run. Both enforced by `ExecutionBudget`. Exceeding either ends the run cleanly with `BudgetExceeded` reported in the run summary.
- **Sandboxing**: there's nothing to sandbox — no file, network, or reflection access exists in the interpreter. The "escape surface" is zero by construction.
- **Errors** are caught at parse time (`ParseError`) and runtime (`RuntimeError`) and reported as structured data on the run summary.

Implementation: ~150 LoC lexer + ~300 LoC parser + ~400 LoC tree-walking interpreter. Well-trodden territory; reference implementations like Crafting Interpreters' Lox map directly.

## The agent loop

One iteration = one cron tick. End to end:

```
[1] Load:  current script + last 10 Generation rows + pending user hints
            from Room

[2] Run:   Sim.run(currentScript, world=World.initial(SEED), maxTicks=1000)
           returns RunResult { finalWorld, actionLog, score, errors }
           World.initial(SEED) always produces byte-identical starting state.

[3] Build prompt:
       - System prompt: "You are an AI gardener writing GardenScript.
                         Read the run summary and rewrite the script to score higher."
       - DSL primer: ~40-line reference card (keywords, builtins, examples)
       - Current script
       - Last RunResult summary (score, key events, any errors)
       - Score history: last 10 generations (number + score)
       - Pending user hints (if any) — "The user suggests: ..."
       - Output format: "<critique>...</critique><script>...</script>"

[4] LLM:   LlmChatModelHelper.conversation.sendMessage(Contents.of(prompt))
           returns Message (synchronous)

[5] Parse: ResponseParser extracts critique + script from the response

[6] Validate: ScriptValidator parses the new script with the DSL parser
              + dry-runs it for 50 ticks against a clean world
              If invalid -> save Generation { status='compile_failed',
                                              critique=parse_error }
                            keep currentScript unchanged
              If valid   -> currentScript := new script

[7] Save:  Insert Generation { gen_number, ts, script, score, critique,
                               log_summary, status='ok' }
           Clear consumed user hints.

[8] Worker exits. Process can be killed; next cron tick wakes the worker.
```

The agent's *entire* iteration is one bounded async task. No daemons, no long-running services, nothing that survives independently. WorkManager handles wake-up scheduling.

## Iteration scheduling

[GardenLabPeriodicWorker.kt](Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/gardenlab/work/GardenLabPeriodicWorker.kt) is a `CoroutineWorker` mirroring [PhoneDataPeriodicWorker](Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataPeriodicWorker.kt).

```kotlin
PeriodicWorkRequestBuilder<GardenLabPeriodicWorker>(intervalMin, MINUTES)
    .setConstraints(Constraints.Builder().build())  // no network constraint, LLM is on-device
    .build()

WorkManager.getInstance(context).enqueueUniquePeriodicWork(
    "gardenlab_iterate",
    ExistingPeriodicWorkPolicy.UPDATE,    // changing interval reschedules cleanly
    request
)
```

- **Interval options**: `15m`, `30m`, `1h`, `3h`, `6h`, `12h`, `24h`. Default `30m`. Changing it via the dropdown calls `IterationScheduler.reschedule(newInterval)` which re-enqueues with `UPDATE`.
- **Pause** cancels the unique work; **Resume** re-enqueues it.
- **Iterate Now** enqueues a one-shot `OneTimeWorkRequest<GardenLabPeriodicWorker>` so the user can trigger an iteration without waiting.
- WorkManager survives Doze mode and reboot; no extra `AlarmManager` plumbing needed.

## Live mode

When `GardenLabScreen` is on screen, the ViewModel runs a tick loop **on a fresh world** using the **latest** script.

- On screen open: ViewModel calls `World.initial(SEED)`, loads the latest script from the most recent `Generation` row, starts the live tick loop, and informs the WebView via `gardenlab.reset(initialState)`.
- **Live ticking**: a coroutine loop wakes every 500 ms, runs one DSL instruction's worth of drone action against the live world, computes the diff vs the previous tick, and posts it to the WebView via `webView.evaluateJavascript("gardenlab.applyDiff(${diffJson})", null)`.
- The WebView's JS (`assets/gardenlab/gardenlab.js`) is rendering-only: it receives diffs, animates the drone tile-to-tile, plays sounds (`plop.mp3` for plant, `dirt.mp3` for harvest, `goal.mp3` for level-up). No game rules in JS.
- The live run ends when the script finishes (1 000 in-game seconds = ~8 minutes wall time at 500 ms/tick), the script crashes, or the user closes the screen. Reopening the screen starts the latest script over from tick 0 against a fresh world.
- **No persistent live-world state** is saved to disk. The live world is fully ephemeral. Persistence lives in the `Generation` history, not in a "current world snapshot."
- If the user opens the screen *while* a `GardenLabPeriodicWorker` iteration is in progress, the live tick loop reads the latest committed Generation and runs that. When the worker commits a new Generation, the live loop is **not** interrupted mid-run — the new script picks up the next time the screen is reopened or the live run ends naturally. This avoids visible "the drone changed brains mid-action" jumps.

## UI structure

Mirrors [TinyGardenScreen.kt](Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/tinygarden/TinyGardenScreen.kt) layout and uses the same composable building blocks (top bar, WebView, conversation panel, `TextAndVoiceInput`):

```
+-------------------------------------------------------------+
|  Garden Lab  —  Gemma-4-E4B-it  —  Gen 47                    |  ← top bar
+-------------------------------------------------------------+
|                                                             |
|     [WebView: 8×8 sprite grid, drone animating, HUD with    |
|      score / energy / coins / next-cron-in]                 |
|                                                             |
+-------------------------------------------------------------+
|  Score over generations  (sparkline / mini-line chart)      |
|  ───────────────────────────────────────                    |
|  Latest critique                                            |
|  "I noticed the drone wasted 14 ticks at the edges. Added   |
|   a boundary check; should free up energy for harvesting."  |
|  ───────────────────────────────────────                    |
|  Generation history  ▾  (tap to load script + replay)       |
+-------------------------------------------------------------+
|  [▶ Iterate Now]  [⏸ Pause]  [Interval: 30m ▾]              |  ← action bar
+-------------------------------------------------------------+
|  💬  "focus on roses this iteration"             [send] [🎙] |  ← TextAndVoiceInput
+-------------------------------------------------------------+
```

User hints typed/spoken into the input row are appended to a `pending_hints` list in `GardenLabUiState` and consumed by the next agent iteration's prompt builder.

## Persistence

A small Room database `GardenLabDb` with two tables:

- `generations` — `id`, `gen_number`, `ts`, `script`, `score`, `critique`, `log_summary`, `status` (`ok` | `compile_failed` | `runtime_error`).
- `settings` — single-row table: `cron_interval_min`, `paused`, `pending_user_hints` (JSON list of strings).

Generation rows are kept forever (script is small text). Full action logs are only kept for the most recent 20 generations to bound storage. **No persistent world state** — the world is regenerated from a fixed seed at the start of every iteration and every live-mode session.

## Failure handling

| Failure | Handling |
|---|---|
| LLM returns no `<script>` tag | Retry once. If still bad, skip iteration; current script keeps running. |
| New script fails DSL parse | Save `Generation { status='compile_failed' }`, store the parse error in `critique`. Keep last good script. The next prompt includes the parse error so the model can fix itself. |
| Script throws at runtime mid-execution | Save partial score earned before the crash. `status='runtime_error'`, error in `log_summary`. Drone freezes in place during live mode; recovers next iteration. |
| Execution budget exceeded | Treated as a normal end-of-run (the script just gets cut off at 1000 ticks or 100k AST visits). Reported in run summary so the model can shorten or optimize. |
| Worker fails (LLM error, etc.) | `Result.retry()` — WorkManager handles backoff and retries. |
| Many cron iterations queue up after long absence | WorkManager runs at most one periodic instance at a time; backlogged iterations are dropped, not replayed. The user just sees the most recent one. This is fine because each iteration is independent and the score graph already shows pacing via timestamps. |

## Verification

**Unit tests** (`Android/src/app/src/test/java/com/google/ai/edge/gallery/customtasks/gardenlab/`):

- `world/SimTest.kt` — same `(world, action)` always produces same output; action invariants (energy decrements, plants grow on schedule, harvest empties tile, drone can't walk into water); score formula edge cases.
- `dsl/LexerTest.kt`, `dsl/ParserTest.kt`, `dsl/InterpreterTest.kt` — round-trip tests, all keywords, all builtins called against a stub world, parse errors, runtime errors, execution budget exhaustion.
- `agent/PromptsTest.kt`, `agent/ResponseParserTest.kt`, `agent/ScriptValidatorTest.kt` — well-formed and malformed model responses, validator catches bad scripts before they reach the database.
- `agent/AgentLoopTest.kt` — full iteration with a fake `LlmChatModelHelper` that returns canned responses; verifies a Generation row is written and the world snapshot updates.

**Manual verification on the Z Fold 7**:

1. Build + `adb install` to the Z Fold 7.
2. Open Lumen → home → Garden Lab task. Download `Gemma-4-E4B-it` if not present (the screen blocks until the model is on-device since it's the only allowed model).
3. Tap into Garden Lab. Confirm Gen 0 (the seed script — see Open Questions) runs in live mode and the drone animates.
4. Tap `[▶ Iterate Now]`. Confirm a Gen 1 row appears in the history with a critique and a (different) score.
5. Set interval to `15m`, swipe Lumen out of recents.
6. Wait 20 minutes.
7. Reopen Lumen → Garden Lab. Confirm at least one new Generation row was produced while the app was closed (the score graph has new bars and the latest script may differ from what you saw).
8. Tap an old generation in the history. Confirm `[Replay]` re-runs that script's action log on the WebView from the same fixed seed and the displayed score matches the saved score (proving determinism).
9. Type a hint ("focus on roses") in the input row. Tap `[▶ Iterate Now]`. Confirm the next critique mentions the hint and the hint is consumed (cleared from `pending_user_hints`).
10. Pause. Confirm WorkManager unique work is cancelled (`adb shell dumpsys jobscheduler | grep gardenlab`).
11. Force-kill Lumen, reopen Garden Lab. Confirm the screen comes up to a fresh world running the latest script — no stale state, no save file corruption (because there is none).

## Open questions for v1 (not blocking the spec)

- **Initial seed script** for Generation 0: hand-written ~30-line reference that does naive farming (move in a spiral, water everything, harvest mature plants), so the model has a working baseline to improve from instead of writing from a blank file. Alternative: empty file, model writes from scratch (riskier — even Gemma-4-E4B-it can stumble cold-starting a custom DSL). **Recommended: hand-written seed.**
- **Score formula**: starting point `coins + 5*plants_harvested - 10*plants_died - max(0, idle_ticks - 50)`. Tunable after first playtest.
- **Sim length per iteration**: 1 000 ticks (~16 in-game minutes at 1 tick/sec). Tunable.

## Future work (explicitly out of scope for v1)

- Multi-drone — would require concurrent action streams and a richer DSL (`spawn`, channels).
- Tech-tree expansion to full *Farmer Was Replaced* parity.
- Move `world/`, `dsl/`, `agent/` into `:shared` for KMP / desktop reuse so Garden Lab can show up in the desktop app too.
- "Tournament mode" — diff two generations side-by-side, race them on the same seed.
- Export script generations as `.py` files for inspection.
- Sharing: export a Generation as a shareable JSON pack so other Lumen users can replay it.
