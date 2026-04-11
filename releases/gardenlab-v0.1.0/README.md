# Garden Lab v0.1.0 — arm64 APK

First release of the [Garden Lab task](../../docs/superpowers/specs/2026-04-11-garden-lab-design.md).

## Download and install

Grab [`lumen-gardenlab-v0.1.0-arm64-v8a.apk`](lumen-gardenlab-v0.1.0-arm64-v8a.apk)
(32 MB) directly from GitHub — tap the "Download" button on the file page
and install it from your Files app, or use:

```sh
adb install lumen-gardenlab-v0.1.0-arm64-v8a.apk
```

This is an **arm64-v8a-only** APK. It runs on any Android phone from
roughly 2019 onwards (pretty much every modern Android device, including
the Pixel 6+, Samsung S9+, and the Z Fold 7 the app was designed for).
It will not install on 32-bit-only x86 emulators.

## What's different from the full debug build

The distributable APK is built from a `releaseCompact` variant that
enables R8 code shrinking and an arm64-v8a ABI filter. The code is the
same as the debug build — it's just about a quarter of the size
(32 MB vs 137 MB) after stripping the other three ABIs and running the
dex through R8.

## Build metadata

| | |
|---|---|
| Source commit | `def9592` — `gardenlab: initial implementation of autonomous DSL-coding task` |
| Branch | `claude/implement-garden-lab-VGHJn` |
| Gradle task | `./gradlew :app:assembleReleaseCompact` |
| Build env | Gradle 8.10.2 / JDK 21 / Android SDK 35 / build-tools 35.0.0 |
| Package | `com.google.aiedge.gallery`, versionCode 23, versionName 1.0.11 |
| minSdk / targetSdk / compileSdk | 31 / 35 / 35 |
| ABI | arm64-v8a only |
| R8 | enabled (minify + resource shrinking) |
| Signing | debug keystore (v2 scheme) |
| Size | 32 MB |
| SHA256 | `e15e5dd0f415e006c5902e68bed5898ff12592d66a2343f582410817d23e6f19` |

## Garden Lab unit tests

All 35 tests pass against `def9592`:

| Suite | Tests |
|---|---|
| `world.SimTest` | 12 |
| `dsl.InterpreterTest` | 7 |
| `dsl.ParserTest` | 4 |
| `dsl.LexerTest` | 3 |
| `agent.ResponseParserTest` | 3 |
| `agent.ScriptValidatorTest` | 3 |
| `agent.AgentLoopTest` | 3 |
| **Total** | **35 · 0 failures** |

Ran with `./gradlew :app:testDebugUnitTest --tests
"com.google.ai.edge.gallery.customtasks.gardenlab.*"`.
