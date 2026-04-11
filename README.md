# Lumen

**On-device AI, everywhere it matters.**

Lumen is a cross-platform desktop application for running open-source large language models fully on-device. Private, fast, and powered by [Ollama](https://ollama.com). Built with Kotlin Multiplatform and Compose Multiplatform, Lumen shares its core business logic with the [Google AI Edge Gallery](https://github.com/google-ai-edge/gallery) Android app through a KMP shared module.

Lumen also runs a **desktop companion server** (`lumen-server`) that the Android app streams phone data into — SMS, call log, contacts, calendar, notifications, clipboard, app usage, photo metadata, files, and location — over a Tailscale tailnet. The server archives everything in Postgres and embeds text-bearing sources with pgvector so chat and agents recall phone context the same way they recall chat history. See the [Phone Data Mining](#phone-data-mining-android--desktop) feature below, or jump straight to the deep-dive at [docs/phone-data-mining.md](docs/phone-data-mining.md).

---

## Architecture

Lumen is structured as a **Kotlin Multiplatform monorepo** with three Gradle modules:

```
gallery/Android/src/
├── app/              Android app (Google AI Edge Gallery, migrated to Koin DI)
├── shared/           KMP shared module (commonMain / androidMain / desktopMain)
│   ├── commonMain/   Data models, interfaces, DI definitions
│   ├── androidMain/  LiteRT inference, HuggingFace downloads, Android DI
│   └── desktopMain/  Ollama HTTP client, JVM settings, desktop DI
└── desktop/          Compose Multiplatform desktop app (Lumen)
    └── src/jvmMain/  UI, theme, navigation, all feature screens
```

### Shared Layer

The `:shared` module contains platform-agnostic business logic that both Android and desktop consume:

| Component | Location | Purpose |
|---|---|---|
| `InferenceEngine` | `commonMain` | Interface for LLM inference (chat, vision, transcription) |
| `ModelRepository` | `commonMain` | Interface for model listing, downloading, deletion |
| `SettingsRepository` | `commonMain` | Interface for app settings persistence |
| `ConversationMessage` | `commonMain` | Serializable chat message with role, content, image support |
| `InferenceConfig` | `commonMain` | Model parameters (temperature, top-k, top-p, max tokens) |
| `AppSettings` | `commonMain` | Theme, Ollama URL, default model preferences |
| `OllamaInferenceEngine` | `desktopMain` | Ktor HTTP client streaming tokens from Ollama `/api/chat` |
| `OllamaModelRepository` | `desktopMain` | Ktor HTTP client for `/api/tags`, `/api/pull`, `/api/delete` |
| `JvmSettingsRepository` | `desktopMain` | JSON file persistence in `~/.config/lumen/` (Linux) or `%APPDATA%\Lumen\` (Windows) |

### Dependency Injection

DI uses **Koin** (KMP-compatible, replacing the Android app's original Hilt):

- `sharedModule` -- common-layer singletons (currently empty, extensible)
- `androidModule` -- Android platform bindings (LiteRT, HuggingFace)
- `desktopModule` -- Desktop platform bindings (Ollama engine, model repo, JVM settings)

### Desktop Platform Implementations

| Android | Desktop | Notes |
|---|---|---|
| LiteRT (on-device) | Ollama (local HTTP) | GPU-accelerated via Ollama |
| HuggingFace OAuth + download | `ollama pull` | Streaming progress |
| Android DataStore | JSON file (`~/.config/lumen/settings.json`) | Platform-appropriate |
| Camera / Gallery | JFileChooser | Native file picker |
| Android mic | `javax.sound.sampled` | 16kHz mono PCM |
| Mobile Actions (device automation) | Desktop Actions (shell, clipboard, files) | Platform-adapted |

---

## Features

Lumen includes all 8 features from the Android app, adapted for desktop:

### AI Chat
Multi-turn streaming conversations with any Ollama model. Supports a **Thinking Mode** toggle that enables chain-of-thought reasoning (for models that support it). Messages stream token-by-token with auto-scroll. Enter to send, Shift+Enter for newline.

### Prompt Lab
A split-pane prompt testing workspace with:
- **4 template modes**: Free Form, Rewrite Tone, Summarize, Code Snippet
- **Style chips** per template (e.g., Formal/Casual/Friendly for Rewrite Tone)
- **Parameter sliders**: Temperature (0-2), Top P (0-1), Max Tokens (64-8192)
- **Live streaming response** in the right panel

### Ask Image
Multimodal image analysis using vision-capable models (e.g., `gemma3`, `llava`):
- Native JFileChooser for image selection (JPG, PNG, GIF, BMP, WebP)
- Image preview with filename
- Streaming analysis response in split view

### Audio Scribe
Voice recording and transcription:
- System microphone capture via `javax.sound.sampled` (16kHz, 16-bit, mono)
- Real-time recording timer
- Transcription via Ollama whisper models

### Agent Skills
Tool-augmented LLM chat with automatic tool dispatch:
- System prompt instructs the model to output structured tool calls
- **Wikipedia tool**: searches and returns article summaries
- Tool calls and results displayed in distinct styled bubbles
- Automatic follow-up: after tool execution, the model synthesizes a final response

### Desktop Actions
Natural language desktop automation via LLM-dispatched actions:
- **Shell**: Execute arbitrary shell commands via `ProcessBuilder`
- **File**: Open files in default applications via `java.awt.Desktop`
- **Clipboard**: Read and write system clipboard via `java.awt.Toolkit`
- **Window management**: List open windows via `wmctrl`
- Destructive operation warnings built into the system prompt

### Tiny Garden
An experimental idle garden mini-game:
- 4 plants (Sunflower, Rose, Tulip, Cactus) with 5 growth stages
- Water plants to trigger growth (advances every 30 seconds after watering)
- AI commentary generated per-watering via the selected model
- Visual growth: emoji size scales with stage, progress bars per plant

### Model Manager + Benchmark
Full Ollama model lifecycle management:
- **Pull**: Download any model by name with streaming progress bars
- **Delete**: Remove models with confirmation dialog
- **Benchmark**: Run inference speed tests (reports tok/s, token count, elapsed time)
- Model cards showing name, size, and ready status

### Phone Data Mining *(Android + Desktop)*
Continuous on-device capture from ten data sources on the phone, streamed over Tailscale to the desktop `lumen-server`, archived in Postgres, and embedded with pgvector so chat and agents pull phone context through the same `memories` table they already use:

- **Ten collectors**: SMS, call log, contacts, calendar, notifications, clipboard, app usage, photos (metadata/EXIF only), files, location
- **Phone UI**: new **Phone Data** card in the Lumen drawer with per-source rows, permission grants, backfill buttons, and a live outbox timeline
- **Network-aware sync**: 250 ms debounced foreground service on Wi-Fi, 15-minute WorkManager periodic on cellular, expedited trigger when the outbox crosses 50 events
- **Idempotent**: everything keyed on `sha256(source|naturalId|capturedAtMs)` so re-running a backfill is free
- **QR pairing**: desktop serves the pairing payload as an SVG QR; phone scans with Google Play Services' code scanner; token stored in `EncryptedSharedPreferences`
- **Server enricher**: parallel `Semaphore(5)` embedding loop, drain-hot-tail scheduling, ~26 events/sec sustained with `nomic-embed-text` on a GTX 1660 Super
- **Memory-worthy vs. archive-only**: `sms`, `notification`, `calendar`, `clipboard`, and `contacts` get embedded with natural-language prose via the existing `EmbeddingService`; `calllog`, `usagestats`, `photos`, `files`, and `location` are archived as structured JSONB for a future quantified-self dashboard

Full architecture, per-collector details, permission matrix, operating numbers, troubleshooting, and a step-by-step guide for adding a new collector: **[docs/phone-data-mining.md](docs/phone-data-mining.md)**.

---

## Tech Stack

| Component | Technology | Version |
|---|---|---|
| Language | Kotlin | 2.2.0 |
| UI Framework | Compose Multiplatform | 1.8.0 |
| Design System | Material Design 3 | (bundled with CMP) |
| DI | Koin | 3.5.6 |
| HTTP Client | Ktor (CIO engine) | 2.3.12 |
| Serialization | kotlinx.serialization | 1.7.3 |
| Coroutines | kotlinx.coroutines | 1.8.1 |
| Font | Nunito (Google Fonts) | Regular, SemiBold, Bold, ExtraBold |
| LLM Backend | Ollama | Any recent version |
| Build System | Gradle (KMP plugin) | 8.8.2 (AGP) |
| Min JVM | JVM 17 | Required by CMP |

---

## Visual Design

Lumen exactly mirrors the Google AI Edge Gallery Android app's visual language:

- **Theme**: Material 3 dark color scheme
- **Font**: Nunito (Regular through ExtraBold weights)
- **Primary color**: Google Blue spectrum (`#A8C7FA` light / `#3174F1` dark)
- **Background**: `#131314` (near-black)
- **Surface containers**: `#1E1F20`, `#282A2C`, `#333537` (layered depth)
- **Wordmark**: "Lumen" in blue gradient (`#A8C7FA` to `#669DF6`), Nunito Bold
- **Task icons**: Gradient-filled rounded squares (Red, Green, Blue, Yellow)
- **Chat bubbles**: Blue (user, right-aligned) / Dark gray (assistant, left-aligned)
- **Card radius**: 24dp
- **Navigation**: Three-level drill-down (Home -> Model List -> Task Screen)
- **Back navigation**: Top bar arrow or Escape key

---

## Prerequisites

1. **JDK 17+** -- required by Compose Multiplatform
2. **Ollama** -- install from [ollama.com](https://ollama.com) and ensure it's running:
   ```bash
   ollama serve
   ```
3. **At least one model pulled**:
   ```bash
   ollama pull gemma3:4b
   ```

### Recommended Models

| Feature | Recommended Models |
|---|---|
| AI Chat | `gemma3:4b`, `gemma3:12b`, `llama3.2:3b`, `qwen2.5:7b`, `mistral:7b`, `deepseek-r1:7b` |
| Ask Image | `gemma3:4b`, `gemma3:12b`, `llava:7b`, `llava:13b` |
| Audio Scribe | `whisper:base`, `whisper:small` |
| Agent Skills | `gemma3:4b`, `qwen2.5:7b`, `mistral:7b` |
| Desktop Actions | `gemma3:4b`, `qwen2.5:7b` |
| Tiny Garden | `gemma3:4b`, `gemma3:12b` |

---

## Build & Run

```bash
# Clone
git clone https://github.com/riley1802/lumen-ai.git
cd lumen-ai/Android/src

# Run the desktop app
./gradlew :desktop:run

# Run shared module tests
./gradlew :shared:allTests

# Build the Android app
./gradlew :app:assembleDebug

# Package a distributable (creates .deb on Linux, .exe on Windows)
./gradlew :desktop:packageDistributionForCurrentOS
```

The desktop app opens at **1280x800** with the Lumen home screen. Ollama must be running on `localhost:11434` (default).

### Build Output Locations

| Target | Output |
|---|---|
| Desktop app (run) | Launches directly |
| Desktop distributable | `desktop/build/compose/binaries/` |
| Android APK | `app/build/outputs/apk/debug/` |
| Shared library (AAR) | `shared/build/outputs/aar/` |

---

## Project Structure

```
Android/src/
├── app/                                    # Android app module
│   ├── build.gradle.kts                    # Koin + :shared dependency
│   └── src/main/java/com/google/ai/edge/gallery/
│       ├── GalleryApplication.kt           # Koin initialization
│       ├── di/AppModule.kt                 # Koin module (ViewModels, repos)
│       └── ...                             # Existing Android screens
│
├── shared/                                 # KMP shared module
│   ├── build.gradle.kts                    # KMP + Android library config
│   └── src/
│       ├── commonMain/kotlin/com/lumen/shared/
│       │   ├── data/
│       │   │   ├── AppSettings.kt          # Theme, Ollama URL, defaults
│       │   │   ├── ConversationMessage.kt  # Chat message with image support
│       │   │   └── InferenceConfig.kt      # Model parameters
│       │   ├── engine/
│       │   │   └── InferenceEngine.kt      # Chat, vision, transcription interface
│       │   ├── repository/
│       │   │   ├── ModelRepository.kt       # Model listing, pull, delete interface
│       │   │   └── SettingsRepository.kt    # Settings persistence interface
│       │   └── di/
│       │       └── SharedModule.kt          # Common Koin module
│       │
│       ├── androidMain/kotlin/com/lumen/shared/di/
│       │   └── AndroidModule.kt             # Android Koin bindings
│       │
│       ├── desktopMain/kotlin/com/lumen/shared/
│       │   ├── engine/
│       │   │   └── OllamaInferenceEngine.kt  # Ktor streaming HTTP to Ollama
│       │   ├── repository/
│       │   │   └── OllamaModelRepository.kt  # Ollama model management
│       │   ├── settings/
│       │   │   └── JvmSettingsRepository.kt   # JSON file persistence
│       │   └── di/
│       │       └── DesktopModule.kt           # Desktop Koin bindings
│       │
│       ├── commonTest/kotlin/com/lumen/shared/
│       │   ├── data/ConversationMessageTest.kt
│       │   └── engine/
│       │       ├── FakeInferenceEngine.kt
│       │       └── InferenceEngineContractTest.kt
│       │
│       └── desktopTest/kotlin/com/lumen/shared/
│           ├── engine/OllamaInferenceEngineTest.kt
│           ├── repository/OllamaModelRepositoryTest.kt
│           └── settings/JvmSettingsRepositoryTest.kt
│
├── desktop/                                # Compose Multiplatform desktop app
│   ├── build.gradle.kts                    # CMP + Material 3 + Koin + packaging
│   └── src/jvmMain/
│       ├── kotlin/com/lumen/desktop/
│       │   ├── Main.kt                     # Entry point (Koin init, window config)
│       │   └── ui/
│       │       ├── theme/
│       │       │   ├── Color.kt            # LumenColors (exact Android tokens)
│       │       │   ├── Type.kt             # Nunito typography scale
│       │       │   └── Theme.kt            # LumenTheme (Material 3 dark)
│       │       ├── navigation/
│       │       │   ├── Screen.kt           # Sealed class nav model
│       │       │   ├── LumenApp.kt         # Back stack + Escape key + Crossfade
│       │       │   └── TaskDefinitions.kt  # 7 tasks with categories + models
│       │       ├── common/
│       │       │   ├── LumenTopBar.kt      # Gradient wordmark, back, menu
│       │       │   └── TaskIcon.kt         # Gradient emoji icon
│       │       ├── home/HomeScreen.kt      # Hero, tabs, featured, 4-col grid
│       │       ├── modellist/ModelListScreen.kt
│       │       ├── chat/ChatScreen.kt
│       │       ├── promptlab/PromptLabScreen.kt
│       │       ├── askimage/AskImageScreen.kt
│       │       ├── audioscribe/AudioScribeScreen.kt
│       │       ├── agentskills/AgentSkillsScreen.kt
│       │       ├── desktopactions/DesktopActionsScreen.kt
│       │       ├── tinygarden/TinyGardenScreen.kt
│       │       └── modelmanager/ModelManagerScreen.kt
│       └── resources/fonts/
│           ├── Nunito-Regular.ttf
│           ├── Nunito-SemiBold.ttf
│           ├── Nunito-Bold.ttf
│           └── Nunito-ExtraBold.ttf
│
├── build.gradle.kts                        # Root build (KMP + CMP plugins)
├── settings.gradle.kts                     # :app, :shared, :desktop modules
└── gradle/libs.versions.toml               # Version catalog
```

---

## Testing

The shared module includes **25 tests** across desktop and Android targets:

```bash
# Run all shared tests (desktop + Android)
./gradlew :shared:allTests

# Run only desktop tests
./gradlew :shared:desktopTest

# Run a specific test class
./gradlew :shared:desktopTest --tests "*OllamaInferenceEngineTest*"
```

| Test Suite | Tests | What It Covers |
|---|---|---|
| `ConversationMessageTest` | 3 | Message creation, roles, image attachment |
| `InferenceEngineContractTest` | 3 | Interface contract via `FakeInferenceEngine` |
| `OllamaInferenceEngineTest` | 2 | Streaming token parsing, reachability check (MockEngine) |
| `OllamaModelRepositoryTest` | 2 | Model list parsing, readiness check (MockEngine) |
| `JvmSettingsRepositoryTest` | 3 | Default values, persistence, flow emission |

All Ktor HTTP tests use `MockEngine` -- no running Ollama instance required.

---

## Configuration

Lumen stores settings in a JSON file:

- **Linux**: `~/.config/lumen/settings.json`
- **Windows**: `%APPDATA%\Lumen\settings.json`

Default settings:
```json
{
    "theme": "SYSTEM",
    "ollamaBaseUrl": "http://localhost:11434",
    "defaultModelName": ""
}
```

To use a non-default Ollama instance, update `ollamaBaseUrl` in the settings file or through the app (when settings UI is added in a future update).

---

## Keyboard Shortcuts

| Key | Action |
|---|---|
| `Escape` | Navigate back |
| `Enter` | Send message (in chat screens) |
| `Shift+Enter` | New line (in chat screens) |

---

## Hilt to Koin Migration

The Android app was migrated from Hilt to Koin to enable KMP compatibility. This was a DI-only change with zero business logic modifications:

- **32 files modified** in the Android `:app` module
- `@HiltViewModel` -> Koin `viewModel { }` registration
- `hiltViewModel()` -> `koinViewModel()` in Composables
- `@AndroidEntryPoint` removed from `MainActivity`
- `@HiltAndroidApp` replaced with `startKoin { }` in `GalleryApplication`
- The Android app continues to build and function identically

---

## License

This project is based on the [Google AI Edge Gallery](https://github.com/google-ai-edge/gallery), licensed under the Apache License 2.0. The Lumen desktop extension and KMP shared module additions follow the same license.

```
Copyright 2025 Google LLC

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0
```
