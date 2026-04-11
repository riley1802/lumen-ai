# Lumen Desktop — Design Spec

**Date:** 2026-04-09
**Status:** Approved

---

## Overview

Lumen is a desktop application for running open-source LLMs fully on-device, inspired by the Google AI Edge Gallery Android app's UI/UX. It shares business logic with the Android app via a Kotlin Multiplatform (KMP) monorepo and targets Linux and Windows via Compose Multiplatform.

**Backend:** Ollama (local HTTP API, GPU-accelerated)
**Framework:** Compose Multiplatform (Kotlin/JVM desktop)
**Inference:** Ollama on desktop; LiteRT on Android (unchanged)

---

## Repository Structure

The existing `gallery/` repo is restructured into a KMP monorepo:

```
gallery/
├── Android/src/            ← existing Android app (Hilt → Koin migration)
├── shared/                 ← NEW: KMP common module
│   ├── commonMain/         ← data models, interfaces, ViewModels, Koin DI
│   ├── androidMain/        ← LiteRT impl, HuggingFace downloader, Android DataStore
│   └── desktopMain/        ← Ollama impl, JVM file I/O, desktop system APIs
└── desktop/                ← NEW: Compose Multiplatform desktop app
    └── src/desktopMain/    ← CMP UI, desktop entry point
```

---

## Shared Layer (`shared/commonMain`)

Everything that does not touch platform APIs lives here and is shared between Android and desktop:

- **Data classes:** `Task`, `Model`, `CategoryInfo`, `InferenceConfig`, `ConversationMessage`, `BenchmarkResult`, `AgentSkill`, `AppSettings`
- **Interfaces:** `InferenceEngine`, `ModelRepository`, `SettingsRepository`, `AudioRecorder`
- **ViewModels:** All ViewModels using Kotlin coroutines + `StateFlow`. Platform-agnostic.
- **Agent Skills logic:** Skill parsing, tool dispatch, conversation management
- **DI modules:** Koin module definitions (platform modules provide actual implementations)

### Key Interface: `InferenceEngine`

```kotlin
// commonMain
interface InferenceEngine {
    suspend fun generate(prompt: String, config: InferenceConfig): Flow<String>
    suspend fun generateWithImage(prompt: String, image: ByteArray, config: InferenceConfig): Flow<String>
    suspend fun transcribe(audio: ByteArray): String
    fun isReady(): Boolean
}

// androidMain  → LitertInferenceEngine
// desktopMain  → OllamaInferenceEngine (Ktor HTTP to localhost:11434)
```

### DI Migration: Hilt → Koin

The Android app's Hilt injection is replaced with Koin, which is KMP-compatible. This is the primary migration cost on the Android side. No business logic changes required.

---

## Platform-Specific Layers

### `androidMain`
- `LitertInferenceEngine` — existing LiteRT inference, unchanged
- `HuggingFaceModelRepository` — existing HuggingFace OAuth + download
- Android `DataStore` settings implementation
- Camera / microphone access
- Mobile Actions tools (device automation)
- Android-specific Compose UI (unchanged from current source)

### `desktopMain`
- `OllamaInferenceEngine` — Ktor HTTP client calling `localhost:11434`
- `OllamaModelRepository` — `ollama list`, `ollama pull`, model status polling
- JVM file-based settings (multiplatform DataStore or `java.util.prefs`)
- JVM file picker, microphone via `javax.sound`
- Desktop Actions implementation (see below)
- System tray integration (optional, phase 2)

---

## Desktop App: Features

All 8 features from the Android app are included. Mobile-specific features are adapted:

| Android Feature | Desktop Equivalent | Notes |
|---|---|---|
| AI Chat | AI Chat | Identical |
| Ask Image | Ask Image | File picker instead of camera; camera optional |
| Audio Scribe | Audio Scribe | System mic via `javax.sound` |
| Prompt Lab | Prompt Lab | Identical |
| Agent Skills | Agent Skills | Identical |
| Mobile Actions | Desktop Actions | See below |
| Tiny Garden | Tiny Garden | Identical |
| Model Manager + Benchmark | Model Manager + Benchmark | Ollama pull/list instead of HuggingFace download |

### Desktop Actions

Replaces Mobile Actions. Natural language → system operations using a fine-tuned function-calling model via Ollama.

**Supported action categories:**
1. **Shell / process:** Run shell commands, launch applications by name
2. **File system:** Open, move, copy, delete files; create directories; read file contents
3. **Clipboard:** Read clipboard, write to clipboard, summarize clipboard content
4. **Window management:** List open windows, focus a window by name, resize (via `wmctrl`/`xdotool` on Linux; Win32 API on Windows)

Actions are executed only after user confirmation for destructive operations (delete, overwrite).

---

## Desktop UI Design

### Visual Language

Exact match to the Android app:

- **Theme:** Material Design 3, dark/light following system preference
- **Font:** Nunito (Regular through Black weights)
- **Color palette:** Copied verbatim from `Color.kt` — Google Blue primary (`#A8C7FA` dark / `#0B57D0` light), surface `#131314` / `#FFFFFF`
- **Task icon gradients:** Red `#E25F57→#DB372D`, Green `#41A15F→#128937`, Blue `#669DF6→#3174F1`, Yellow `#FDD45D→#CAA12A`
- **Card radius:** 24dp
- **Custom colors class:** `CustomColors` is moved to `commonMain` and applied identically on both platforms

### Branding

- App name: **Lumen**
- Wordmark: "Lumen" in blue gradient (`#A8C7FA → #669DF6`), Nunito Bold
- No Google branding anywhere
- Tagline: *"On-device AI, everywhere it matters."*
- Credits Ollama and LiteRT in the home screen intro text

### Navigation Flow

Identical to Android — same three-level drill-down:

```
Home Screen
  └─► Model List (for selected task)
        └─► Task Screen (chat / image / audio / etc.)
```

Back navigation via back button or `Escape` key on desktop.

### Home Screen Layout

Matches Android `gm4=true` mode with columns widened for desktop:

1. **Top app bar:** hamburger menu, "Lumen" wordmark
2. **Hero header:** tagline + intro text
3. **Featured section:** AI Chat and Agent Skills as full-width horizontal cards
4. **"Explore use cases" label**
5. **Category tabs:** pill-shaped (`LLM`, `Experimental`), blue fill when active, horizontal pager
6. **4-column task grid** (vs. Android's 2-column): square cards with gradient icon, model count, title, short description

### Task Screen Layout

Matches Android exactly:
- Top app bar with back arrow, task name, model selector dropdown
- Task-specific content fills remaining space
- Model download/pull status panel when model is not ready

### Model Manager Screen

Same slide-up animation from home. Shows all Ollama-available models with:
- Pull status (downloaded / not downloaded / pulling with progress)
- `ollama pull <model>` triggered from the UI
- Benchmark button per model (runs inference speed test)

---

## Technical Decisions

| Decision | Choice | Reason |
|---|---|---|
| DI framework | Koin | KMP-compatible; Hilt is Android-only |
| HTTP client (Ollama) | Ktor | KMP-compatible |
| Settings persistence | Multiplatform DataStore | Same API as Android; JVM backend on desktop |
| Desktop window | `singleWindowApplication()` | Standard CMP desktop entry point |
| Build system | Gradle with KMP plugin | Existing Gradle setup extended |
| Min JVM | JVM 17 | Required by Compose Multiplatform |
| Packaging | `jpackage` (bundled JRE) | Self-contained `.deb` / `.exe` installer |

---

## Out of Scope

- iOS target (not requested)
- Cloud/remote inference (all local)
- Sync between Android and desktop (separate data stores)
- System tray (phase 2)
- Auto-update mechanism (phase 2)

---

## Build & Run

```bash
# Desktop
./gradlew :desktop:run

# Android (unchanged)
./gradlew :Android:src:app:installDebug

# Package desktop distributable
./gradlew :desktop:packageDistributionForCurrentOS
```
