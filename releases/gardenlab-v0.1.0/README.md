# Garden Lab v0.1.0 — debug APK

First build of the [Garden Lab task](../../docs/superpowers/specs/2026-04-11-garden-lab-design.md).

## What's here

The APK is 137 MB, above GitHub's 100 MB per-file push limit, so it's
split into two chunks (`part00`, `part01`). Reassemble before installing.

```
app-debug.apk.part00     80 MB
app-debug.apk.part01     57 MB
reassemble.sh            rebuilds app-debug.apk and verifies the sha256
chunks.sha256            chunk checksums (validated by the script)
```

## Build metadata

| | |
|---|---|
| Commit | `def9592` |
| Branch | `claude/implement-garden-lab-VGHJn` |
| Build | `./gradlew :app:assembleDebug` |
| Build env | Gradle 8.10.2 / JDK 21 / Android SDK 35 / build-tools 35.0.0 |
| Package | `com.google.aiedge.gallery` versionCode 23, versionName 1.0.11 |
| minSdk / targetSdk / compileSdk | 31 / 35 / 35 |
| Size | 137 MB (143,153,422 bytes) |
| SHA256 | `4b5dc57a2f19ecd203115710df4ac08ac316d2d4847ac00111252ff54964c8c1` |

## Reassemble + install

```sh
./reassemble.sh           # produces app-debug.apk, verifies sha256
adb install app-debug.apk
```

The reassembly script is tiny — just `cat part00 part01 > app-debug.apk`
with a sha256 check. See `reassemble.sh`.

## Garden Lab unit tests

All 35 tests pass: `world.SimTest` (12), `dsl.InterpreterTest` (7),
`dsl.ParserTest` (4), `dsl.LexerTest` (3), `agent.ResponseParserTest` (3),
`agent.ScriptValidatorTest` (3), `agent.AgentLoopTest` (3).

Ran with `./gradlew :app:testDebugUnitTest --tests
"com.google.ai.edge.gallery.customtasks.gardenlab.*"` against commit
`def9592`.
