# Lumen -- Android App

The Android module of the Lumen monorepo. This is the original [Google AI Edge Gallery](https://github.com/google-ai-edge/gallery) Android app, migrated from Hilt to Koin for KMP compatibility.

## Changes from Upstream

- **DI migration**: Hilt replaced with Koin (32 files modified, zero business logic changes)
- **`:shared` dependency**: The app now depends on the `:shared` KMP module for common data models and interfaces
- **Project rename**: Root project renamed from "AI Edge Gallery" to "Lumen"

## Build

```bash
cd Android/src
./gradlew :app:assembleDebug
./gradlew :app:installDebug   # requires connected device or emulator
```

## Module Dependencies

```
:app  -->  :shared (commonMain + androidMain)
```

The `:shared` module provides `InferenceEngine`, `ModelRepository`, and `SettingsRepository` interfaces. On Android, the `:app` module registers its own implementations (LiteRT, HuggingFace) via the Koin `appModule`.

See the [root README](../README.md) for full project documentation.
