# Garden Lab v0.1.0 — debug APK build

First build of the [Garden Lab](../specs/2026-04-11-garden-lab-design.md) task.

- Commit: def9592 (`gardenlab: initial implementation of autonomous DSL-coding task`)
- Branch: `claude/implement-garden-lab-VGHJn`
- Build: `./gradlew :app:assembleDebug`
- Build env: Gradle 8.10.2, JDK 21, Android SDK 35, build-tools 35.0.0
- Output path: `Android/src/app/build/outputs/apk/debug/app-debug.apk`
- Staged (outside repo, 137 MB > GitHub's 100 MB limit): `/home/user/lumen-apk-release/lumen-gardenlab-debug.apk`
- Size: 137 MB
- SHA256: `4b5dc57a2f19ecd203115710df4ac08ac316d2d4847ac00111252ff54964c8c1`

## Package metadata

```
package: name='com.google.aiedge.gallery' versionCode='23' versionName='1.0.11'
sdkVersion: 31
targetSdkVersion: 35
compileSdkVersion: 35
```

## Garden Lab unit tests

| Suite | Tests | Failures |
|---|---|---|
| `world.SimTest` | 12 | 0 |
| `dsl.LexerTest` | 3 | 0 |
| `dsl.ParserTest` | 4 | 0 |
| `dsl.InterpreterTest` | 7 | 0 |
| `agent.ResponseParserTest` | 3 | 0 |
| `agent.ScriptValidatorTest` | 3 | 0 |
| `agent.AgentLoopTest` | 3 | 0 |
| **Total** | **35** | **0** |

## Notes

The binary itself is not committed to the repo — at 137 MB it exceeds
GitHub's 100 MB file limit and we don't use Git LFS. Upload the APK as a
release asset manually, e.g.:

```
gh release create gardenlab-v0.1.0 \
    /home/user/lumen-apk-release/lumen-gardenlab-debug.apk \
    --title "Garden Lab v0.1.0" \
    --target def9592 \
    --notes-file docs/superpowers/builds/2026-04-11-gardenlab-v0.1.0.md
```
