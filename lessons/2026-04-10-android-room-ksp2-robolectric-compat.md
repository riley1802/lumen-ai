# Android Room + KSP2 + Robolectric Compatibility (Task 10)

## What went wrong

Three pre-existing build blockers prevented the Room DAO tests from running:

### 1. KSP version mismatch (`unexpected jvm signature V`)
- **Root cause**: `ksp = "2.3.6"` in libs.versions.toml was built against Kotlin stdlib `2.3.0`, but `kotlin = "2.2.0"`. KSP plugin version must match the Kotlin compiler version.
- **Fix**: Downgraded KSP to `2.2.0-2.0.2` (the KSP2 release for Kotlin 2.2.0).

### 2. Room 2.6.1 incompatible with KSP2 AA mode
- **Root cause**: Room 2.6.1's KSP processor (`RoomKspProcessor`) threw `unexpected jvm signature V` when run under KSP2 AA mode.
- **Fix**: Upgraded Room to `2.7.0` which has native KSP2 support.

### 3. Moshi codegen incompatible with KSP2 AA mode
- **Root cause**: `moshi-kotlin-codegen:1.15.2` uses `symbol-processing-api:1.9.0-1.0.13` (KSP1 API) and fails under KSP2 AA mode. Same `unexpected jvm signature V` error.
- **Fix**: Removed `ksp(libs.moshi.kotlin.codegen)` from build.gradle.kts. The `moshi-kotlin` reflection adapter was already present and handles all `@JsonClass(generateAdapter = true)` usages without codegen. Minor performance trade-off (reflection vs generated adapters) but acceptable for an app.
- **Note**: Moshi 1.15.2 is the latest stable and has no KSP2 fix. Do not re-add codegen until a compatible Moshi version ships.

### 4. Robolectric 4.13 doesn't support SDK 35
- **Root cause**: App `targetSdk = 35` but Robolectric 4.13 `maxSdkVersion = 34`. Error: `Package targetSdkVersion=35 > maxSdkVersion=34`.
- **Fix**: Upgraded Robolectric to `4.14.1`.

### 5. Koin `startKoin` called on every test setUp
- **Root cause**: Robolectric instantiates the real `GalleryApplication` which calls `startKoin()`. After the first test, subsequent `setUp()` calls fail with `KoinAppAlreadyStartedException`.
- **Fix**: Added `@Config(application = android.app.Application::class)` to the test class to use a bare `Application` instead of `GalleryApplication`. This is the correct pattern for unit tests that don't need the app's DI container.

## How to prevent

- When setting `ksp` version in libs.versions.toml, always use the format `{kotlin_version}-{ksp_release}` (e.g., `2.2.0-2.0.2` for Kotlin 2.2.0). Never use a standalone KSP2 version that doesn't match your Kotlin version.
- After upgrading Kotlin, check Room and KSP compatibility: Room 2.7.0+ for KSP2.
- Robolectric version must be >= 4.14 for SDK 35 apps.
- All Robolectric tests on this project need `@Config(application = android.app.Application::class)` to avoid Koin conflicts.
- Do not add `moshi-kotlin-codegen` back until Moshi releases a KSP2-compatible version.
