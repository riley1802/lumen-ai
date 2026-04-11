# Garden Lab v0.1.0 — arm64 APK

First release of the [Garden Lab task](../../docs/superpowers/specs/2026-04-11-garden-lab-design.md).

## Download and install

Grab [`lumen-gardenlab-v0.1.0-arm64-v8a.apk`](lumen-gardenlab-v0.1.0-arm64-v8a.apk)
(89 MB) directly from GitHub — tap the "Download" button on the file page
and install it from your Files app, or use:

```sh
adb install lumen-gardenlab-v0.1.0-arm64-v8a.apk
```

This is an **arm64-v8a-only** APK. It runs on any Android phone from
roughly 2019 onwards (pretty much every modern Android device, including
the Pixel 6+, Samsung S9+, and the Z Fold 7 the app was designed for).
It will not install on 32-bit-only x86 emulators.

## What's different from `assembleDebug`

The APK is built from a `releaseFat` variant that:

1. Initializes from `release` (so `isDebuggable = false`, which drops
   per-line debug info from the dex and knocks ~50 MB off the debug APK
   size — this is the single biggest saving).
2. Keeps R8 and resource shrinking **disabled**, so no application code
   is stripped. This is the same choice the upstream `release` buildType
   makes — the project has a lot of reflection-based DI + ML native
   bridges that don't play well with aggressive shrinking.
3. Adds an `abi { include("arm64-v8a") }` filter that drops the x86,
   x86_64, and armeabi-v7a native libs from the APK (saves ~26 MB).
4. Signs with the debug keystore so it can be sideloaded without any
   extra setup.

Net result: 137 MB debug → 89 MB release-fat arm64 APK containing the
exact same application code, with nothing R8-removed.

## Build metadata

| | |
|---|---|
| Source commit | `def9592` — `gardenlab: initial implementation of autonomous DSL-coding task` |
| Branch | `claude/implement-garden-lab-VGHJn` |
| Gradle task | `./gradlew :app:assembleReleaseFat` |
| Build env | Gradle 8.10.2 / JDK 21 / Android SDK 35 / build-tools 35.0.0 |
| Package | `com.google.aiedge.gallery`, versionCode 23, versionName 1.0.11 |
| minSdk / targetSdk / compileSdk | 31 / 35 / 35 |
| ABI | arm64-v8a only |
| R8 | disabled |
| Signing | debug keystore (v2 APK Signature Scheme) |
| Size | 93,181,813 bytes (89 MB) |
| SHA256 | `97778d6beda04f534c539b85cd7ca8dab3745e3b12cbbf0e5a6b42b7689b00ba` |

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
