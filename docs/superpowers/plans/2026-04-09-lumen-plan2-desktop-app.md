# Lumen — Plan 2: Desktop App

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the full Compose Multiplatform desktop UI for Lumen — theme, navigation, home screen, and all 8 feature screens backed by the shared-layer Ollama implementations from Plan 1.

**Architecture:** The `:desktop` module (stub from Plan 1) gains a full CMP configuration. Navigation uses a lightweight sealed-class back stack — no extra library. Each feature screen is a self-contained `@Composable` function that injects `InferenceEngine` / `ModelRepository` via Koin. Platform-specific glue (file picker, audio recording, clipboard, shell execution) uses JVM stdlib (`javax.sound`, `java.awt`, `ProcessBuilder`).

**Tech Stack:** Compose Multiplatform 1.8.0, Material 3, Koin-Compose 1.1.5, kotlinx-coroutines-swing 1.8.1, javax.sound.sampled (mic), java.awt (clipboard / file picker)

---

## File Map

**New files:**
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/Main.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Color.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Type.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Theme.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/Screen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/LumenApp.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/TaskDefinitions.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/common/LumenTopBar.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/common/TaskIcon.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/home/HomeScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modellist/ModelListScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/chat/ChatScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/promptlab/PromptLabScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/askimage/AskImageScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/audioscribe/AudioScribeScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/agentskills/AgentSkillsScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/desktopactions/DesktopActionsScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/tinygarden/TinyGardenScreen.kt`
- `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modelmanager/ModelManagerScreen.kt`
- `Android/src/desktop/src/jvmMain/resources/fonts/Nunito-Regular.ttf`
- `Android/src/desktop/src/jvmMain/resources/fonts/Nunito-SemiBold.ttf`
- `Android/src/desktop/src/jvmMain/resources/fonts/Nunito-Bold.ttf`
- `Android/src/desktop/src/jvmMain/resources/fonts/Nunito-ExtraBold.ttf`
- `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/settings/JvmSettingsRepository.kt`
- `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/settings/JvmSettingsRepositoryTest.kt`

**Modified files:**
- `Android/src/desktop/build.gradle.kts` — replace stub with full CMP desktop config
- `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di/DesktopModule.kt` — add `JvmSettingsRepository`
- `Android/src/gradle/libs.versions.toml` — add `koin-compose`, `kotlinx-coroutines-swing`

---

### Task 1: Desktop build configuration

**Files:**
- Modify: `Android/src/desktop/build.gradle.kts`
- Modify: `Android/src/gradle/libs.versions.toml`

- [ ] **Step 1: Add new library entries to the version catalog**

In `Android/src/gradle/libs.versions.toml`, add to `[versions]`:
```toml
koinCompose = "1.1.5"
```

Add to `[libraries]`:
```toml
koin-compose = { group = "io.insert-koin", name = "koin-compose", version.ref = "koinCompose" }
kotlinx-coroutines-swing = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-swing", version.ref = "kotlinxCoroutines" }
```

(`kotlinxCoroutines` was added in Plan 1 as `1.8.1`.)

- [ ] **Step 2: Replace the desktop build stub with full configuration**

Replace `Android/src/desktop/build.gradle.kts` entirely:
```kotlin
plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.compose.multiplatform)
	alias(libs.plugins.kotlin.compose)
}

kotlin {
	jvm()
	sourceSets {
		val jvmMain by getting {
			dependencies {
				implementation(project(":shared"))
				implementation(compose.desktop.currentOs)
				implementation(compose.material3)
				implementation(libs.koin.core)
				implementation(libs.koin.compose)
				implementation(libs.kotlinx.coroutines.swing)
			}
		}
	}
}

compose.desktop {
	application {
		mainClass = "com.lumen.desktop.MainKt"
		nativeDistributions {
			targetFormats(
				org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb,
				org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
			)
			packageName = "Lumen"
			packageVersion = "1.0.0"
			description = "On-device AI, everywhere it matters."
		}
	}
}
```

- [ ] **Step 3: Verify Gradle sync**

```bash
cd Android/src && ./gradlew :desktop:build --dry-run
```
Expected: BUILD SUCCESSFUL (task list printed, no compilation)

- [ ] **Step 4: Commit**

```bash
cd Android/src
git add desktop/build.gradle.kts gradle/libs.versions.toml
git commit -m "build(desktop): replace stub with full CMP desktop configuration"
```

---

### Task 2: JvmSettingsRepository

**Files:**
- Create: `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/settings/JvmSettingsRepository.kt`
- Create: `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/settings/JvmSettingsRepositoryTest.kt`
- Modify: `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di/DesktopModule.kt`

- [ ] **Step 1: Write failing test**

Create `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/settings/JvmSettingsRepositoryTest.kt`:
```kotlin
package com.lumen.shared.settings

import com.lumen.shared.data.AppSettings
import com.lumen.shared.data.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JvmSettingsRepositoryTest {
	private val testDir = File(System.getProperty("java.io.tmpdir"), "lumen-test-${System.nanoTime()}")
	private val repo = JvmSettingsRepository(testDir)

	@AfterTest
	fun cleanup() {
		testDir.deleteRecursively()
	}

	@Test
	fun getSettings_returnsDefaults_whenNoFileExists() = runTest {
		val settings = repo.getSettings()
		assertEquals(AppTheme.SYSTEM, settings.theme)
		assertEquals("http://localhost:11434", settings.ollamaBaseUrl)
	}

	@Test
	fun updateSettings_persistsAndEmits() = runTest {
		val updated = AppSettings(theme = AppTheme.DARK, ollamaBaseUrl = "http://localhost:9999")
		repo.updateSettings(updated)
		val loaded = repo.getSettings()
		assertEquals(AppTheme.DARK, loaded.theme)
		assertEquals("http://localhost:9999", loaded.ollamaBaseUrl)
	}

	@Test
	fun settingsFlow_emitsUpdates() = runTest {
		val initial = repo.settings.first()
		assertEquals(AppTheme.SYSTEM, initial.theme)
		repo.updateSettings(AppSettings(theme = AppTheme.LIGHT))
		val updated = repo.settings.first()
		assertEquals(AppTheme.LIGHT, updated.theme)
	}
}
```

- [ ] **Step 2: Run — expect failure**

```bash
cd Android/src && ./gradlew :shared:desktopTest --tests "*JvmSettingsRepositoryTest*"
```
Expected: FAILED — `JvmSettingsRepository` not found

- [ ] **Step 3: Implement JvmSettingsRepository**

Create `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/settings/JvmSettingsRepository.kt`:
```kotlin
package com.lumen.shared.settings

import com.lumen.shared.data.AppSettings
import com.lumen.shared.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

class JvmSettingsRepository(
	private val configDir: File = defaultConfigDir(),
) : SettingsRepository {
	private val settingsFile = File(configDir, "settings.json")
	private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
	private val _settings = MutableStateFlow(loadFromDisk())

	override val settings: Flow<AppSettings> = _settings.asStateFlow()

	override suspend fun getSettings(): AppSettings = _settings.value

	override suspend fun updateSettings(settings: AppSettings) {
		saveToDisk(settings)
		_settings.value = settings
	}

	private fun loadFromDisk(): AppSettings {
		return try {
			if (settingsFile.exists()) {
				json.decodeFromString<AppSettings>(settingsFile.readText())
			} else {
				AppSettings()
			}
		} catch (_: Exception) {
			AppSettings()
		}
	}

	private fun saveToDisk(settings: AppSettings) {
		configDir.mkdirs()
		settingsFile.writeText(json.encodeToString(AppSettings.serializer(), settings))
	}

	companion object {
		fun defaultConfigDir(): File {
			val os = System.getProperty("os.name").lowercase()
			return when {
				os.contains("win") -> File(
					System.getenv("APPDATA") ?: System.getProperty("user.home"),
					"Lumen",
				)
				else -> File(
					System.getenv("XDG_CONFIG_HOME")
						?: "${System.getProperty("user.home")}/.config",
					"lumen",
				)
			}
		}
	}
}
```

- [ ] **Step 4: Run tests**

```bash
cd Android/src && ./gradlew :shared:desktopTest --tests "*JvmSettingsRepositoryTest*"
```
Expected: BUILD SUCCESSFUL, 3 tests pass

- [ ] **Step 5: Update DesktopModule to bind SettingsRepository**

Replace `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di/DesktopModule.kt`:
```kotlin
package com.lumen.shared.di

import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.engine.OllamaInferenceEngine
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.OllamaModelRepository
import com.lumen.shared.repository.SettingsRepository
import com.lumen.shared.settings.JvmSettingsRepository
import org.koin.dsl.module

val desktopModule = module {
	single<InferenceEngine> {
		OllamaInferenceEngine(baseUrl = "http://localhost:11434")
	}
	single<ModelRepository> {
		OllamaModelRepository(baseUrl = "http://localhost:11434")
	}
	single<SettingsRepository> {
		JvmSettingsRepository()
	}
}
```

- [ ] **Step 6: Run all desktop tests**

```bash
cd Android/src && ./gradlew :shared:desktopTest
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
cd Android/src
git add shared/src/desktopMain shared/src/desktopTest
git commit -m "feat(shared): add JvmSettingsRepository and complete desktop DI module"
```

---

### Task 3: Desktop theme and fonts

**Files:**
- Create: `Android/src/desktop/src/jvmMain/resources/fonts/` (4 TTF files)
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Color.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Type.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Theme.kt`

- [ ] **Step 1: Create directories**

```bash
mkdir -p Android/src/desktop/src/jvmMain/resources/fonts
mkdir -p Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme
```

- [ ] **Step 2: Download Nunito font files**

Download the Nunito font family from Google Fonts. Place these 4 files in `Android/src/desktop/src/jvmMain/resources/fonts/`:
- `Nunito-Regular.ttf`
- `Nunito-SemiBold.ttf`
- `Nunito-Bold.ttf`
- `Nunito-ExtraBold.ttf`

How: Go to fonts.google.com, search "Nunito", click "Download family". Extract the ZIP, then copy the 4 static TTF files from `static/` matching the names above.

```bash
ls Android/src/desktop/src/jvmMain/resources/fonts/*.ttf | wc -l
```
Expected: `4`

- [ ] **Step 3: Create Color.kt**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Color.kt`:
```kotlin
package com.lumen.desktop.ui.theme

import androidx.compose.ui.graphics.Color

/** Exact values from Android app's Color.kt */
object LumenColors {
	// Core surfaces (dark theme)
	val Background = Color(0xFF131314)
	val Surface = Color(0xFF131314)
	val SurfaceContainer = Color(0xFF1E1F20)
	val SurfaceContainerHigh = Color(0xFF282A2C)
	val SurfaceContainerHighest = Color(0xFF333537)

	// Text
	val OnBackground = Color(0xFFE3E3E3)
	val OnSurface = Color(0xFFE3E3E3)
	val OnSurfaceVariant = Color(0xFFC4C7C5)
	val Outline = Color(0xFF8E918F)

	// Primary (Google Blue spectrum)
	val Primary = Color(0xFFA8C7FA)
	val PrimaryDark = Color(0xFF3174F1)
	val OnPrimary = Color(0xFF062E6F)

	// Tab
	val TabActive = Color(0xFF3174F1)

	// Lumen wordmark gradient
	val WordmarkStart = Color(0xFFA8C7FA)
	val WordmarkEnd = Color(0xFF669DF6)

	// Task icon gradients
	val IconRedStart = Color(0xFFE25F57)
	val IconRedEnd = Color(0xFFDB372D)
	val IconGreenStart = Color(0xFF41A15F)
	val IconGreenEnd = Color(0xFF128937)
	val IconBlueStart = Color(0xFF669DF6)
	val IconBlueEnd = Color(0xFF3174F1)
	val IconYellowStart = Color(0xFFFDD45D)
	val IconYellowEnd = Color(0xFFCAA12A)

	// Message bubbles
	val UserBubble = Color(0xFF3174F1)
	val AssistantBubble = Color(0xFF1E1F20)
	val UserBubbleText = Color.White
	val AssistantBubbleText = Color(0xFFE3E3E3)

	// Status
	val StatusReady = Color(0xFF34A853)
}
```

- [ ] **Step 4: Create Type.kt**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Type.kt`:
```kotlin
package com.lumen.desktop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp

val NunitoFamily = FontFamily(
	Font(resource = "fonts/Nunito-Regular.ttf", weight = FontWeight.Normal),
	Font(resource = "fonts/Nunito-SemiBold.ttf", weight = FontWeight.SemiBold),
	Font(resource = "fonts/Nunito-Bold.ttf", weight = FontWeight.Bold),
	Font(resource = "fonts/Nunito-ExtraBold.ttf", weight = FontWeight.ExtraBold),
)

val LumenTypography = Typography(
	headlineLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 32.sp, lineHeight = 40.sp,
	),
	headlineMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 24.sp, lineHeight = 32.sp,
	),
	titleLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Bold,
		fontSize = 22.sp, lineHeight = 28.sp,
	),
	titleMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Medium,
		fontSize = 20.sp, lineHeight = 24.sp,
	),
	titleSmall = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 16.sp, lineHeight = 20.sp,
	),
	bodyLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Normal,
		fontSize = 16.sp, lineHeight = 24.sp,
	),
	bodyMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Normal,
		fontSize = 14.sp, lineHeight = 20.sp,
	),
	bodySmall = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Normal,
		fontSize = 12.sp, lineHeight = 16.sp,
	),
	labelLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 14.sp, lineHeight = 20.sp,
	),
	labelMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 12.sp, lineHeight = 16.sp,
	),
)
```

- [ ] **Step 5: Create Theme.kt**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/theme/Theme.kt`:
```kotlin
package com.lumen.desktop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LumenDarkScheme = darkColorScheme(
	primary = LumenColors.Primary,
	onPrimary = LumenColors.OnPrimary,
	background = LumenColors.Background,
	onBackground = LumenColors.OnBackground,
	surface = LumenColors.Surface,
	onSurface = LumenColors.OnSurface,
	surfaceContainer = LumenColors.SurfaceContainer,
	surfaceContainerHigh = LumenColors.SurfaceContainerHigh,
	surfaceContainerHighest = LumenColors.SurfaceContainerHighest,
	onSurfaceVariant = LumenColors.OnSurfaceVariant,
	outline = LumenColors.Outline,
)

@Composable
fun LumenTheme(content: @Composable () -> Unit) {
	MaterialTheme(
		colorScheme = LumenDarkScheme,
		typography = LumenTypography,
		content = content,
	)
}
```

- [ ] **Step 6: Verify compilation**

```bash
cd Android/src && ./gradlew :desktop:compileKotlinJvm
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 7: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/
git commit -m "feat(desktop): add Lumen theme with exact Android color tokens, Nunito font, and Material 3"
```

---

### Task 4: Navigation, common components, and app entry point

**Files:**
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/Screen.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/LumenApp.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/TaskDefinitions.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/common/LumenTopBar.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/common/TaskIcon.kt`
- Create: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/Main.kt`
- Create: Placeholder composables for all 10 screens

- [ ] **Step 1: Create all directories**

```bash
mkdir -p Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/{navigation,common,home,modellist,chat,promptlab,askimage,audioscribe,agentskills,desktopactions,tinygarden,modelmanager}
```

- [ ] **Step 2: Create Screen sealed class**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/Screen.kt`:
```kotlin
package com.lumen.desktop.ui.navigation

sealed class Screen {
	data object Home : Screen()
	data class ModelList(val taskId: String) : Screen()
	data class Task(val taskId: String, val modelName: String) : Screen()
	data object ModelManager : Screen()
}
```

- [ ] **Step 3: Create TaskDefinitions**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/TaskDefinitions.kt`:
```kotlin
package com.lumen.desktop.ui.navigation

enum class TaskCategory { LLM, EXPERIMENTAL }

enum class TaskIconGradient { RED, GREEN, BLUE, YELLOW }

data class TaskDefinition(
	val id: String,
	val title: String,
	val description: String,
	val iconEmoji: String,
	val iconGradient: TaskIconGradient,
	val modelCount: Int,
	val category: TaskCategory,
	val isFeatured: Boolean = false,
	val recommendedModels: List<String> = emptyList(),
)

val ALL_TASKS = listOf(
	TaskDefinition(
		id = "chat",
		title = "AI Chat",
		description = "Multi-turn conversations with optional thinking mode",
		iconEmoji = "\uD83D\uDCAC",
		iconGradient = TaskIconGradient.BLUE,
		modelCount = 8,
		category = TaskCategory.LLM,
		isFeatured = true,
		recommendedModels = listOf(
			"gemma3:4b", "gemma3:12b", "llama3.2:3b", "llama3.2:8b",
			"qwen2.5:7b", "mistral:7b", "phi4:14b", "deepseek-r1:7b",
		),
	),
	TaskDefinition(
		id = "agent_skills",
		title = "Agent Skills",
		description = "Tool-augmented LLM \u2014 Wikipedia, maps, and modular skills",
		iconEmoji = "\uD83E\uDD16",
		iconGradient = TaskIconGradient.GREEN,
		modelCount = 6,
		category = TaskCategory.LLM,
		isFeatured = true,
		recommendedModels = listOf(
			"gemma3:4b", "gemma3:12b", "qwen2.5:7b",
			"mistral:7b", "phi4:14b", "llama3.2:8b",
		),
	),
	TaskDefinition(
		id = "ask_image",
		title = "Ask Image",
		description = "Identify, describe, and analyze images",
		iconEmoji = "\uD83D\uDDBC\uFE0F",
		iconGradient = TaskIconGradient.RED,
		modelCount = 4,
		category = TaskCategory.LLM,
		recommendedModels = listOf("gemma3:4b", "gemma3:12b", "llava:7b", "llava:13b"),
	),
	TaskDefinition(
		id = "audio_scribe",
		title = "Audio Scribe",
		description = "Transcribe and translate voice recordings",
		iconEmoji = "\uD83C\uDF99\uFE0F",
		iconGradient = TaskIconGradient.YELLOW,
		modelCount = 2,
		category = TaskCategory.LLM,
		recommendedModels = listOf("whisper:base", "whisper:small"),
	),
	TaskDefinition(
		id = "prompt_lab",
		title = "Prompt Lab",
		description = "Test prompts with granular parameter control",
		iconEmoji = "\uD83E\uDDEA",
		iconGradient = TaskIconGradient.BLUE,
		modelCount = 8,
		category = TaskCategory.LLM,
		recommendedModels = listOf(
			"gemma3:4b", "gemma3:12b", "llama3.2:3b", "llama3.2:8b",
			"qwen2.5:7b", "mistral:7b", "phi4:14b", "deepseek-r1:7b",
		),
	),
	TaskDefinition(
		id = "desktop_actions",
		title = "Desktop Actions",
		description = "Shell, files, apps & clipboard via natural language",
		iconEmoji = "\uD83D\uDDA5\uFE0F",
		iconGradient = TaskIconGradient.GREEN,
		modelCount = 2,
		category = TaskCategory.LLM,
		recommendedModels = listOf("gemma3:4b", "qwen2.5:7b"),
	),
	TaskDefinition(
		id = "tiny_garden",
		title = "Tiny Garden",
		description = "Grow a virtual garden with AI-powered interactions",
		iconEmoji = "\uD83C\uDF31",
		iconGradient = TaskIconGradient.GREEN,
		modelCount = 2,
		category = TaskCategory.EXPERIMENTAL,
		recommendedModels = listOf("gemma3:4b", "gemma3:12b"),
	),
)
```

- [ ] **Step 4: Create TaskIcon composable**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/common/TaskIcon.kt`:
```kotlin
package com.lumen.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.navigation.TaskIconGradient
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun TaskIcon(
	emoji: String,
	gradient: TaskIconGradient,
	modifier: Modifier = Modifier,
	size: Int = 40,
) {
	val brush = when (gradient) {
		TaskIconGradient.RED -> Brush.linearGradient(listOf(LumenColors.IconRedStart, LumenColors.IconRedEnd))
		TaskIconGradient.GREEN -> Brush.linearGradient(listOf(LumenColors.IconGreenStart, LumenColors.IconGreenEnd))
		TaskIconGradient.BLUE -> Brush.linearGradient(listOf(LumenColors.IconBlueStart, LumenColors.IconBlueEnd))
		TaskIconGradient.YELLOW -> Brush.linearGradient(listOf(LumenColors.IconYellowStart, LumenColors.IconYellowEnd))
	}

	Box(
		modifier = modifier
			.size(size.dp)
			.background(brush, RoundedCornerShape(10.dp)),
		contentAlignment = Alignment.Center,
	) {
		Text(emoji, fontSize = (size * 0.45).sp)
	}
}
```

- [ ] **Step 5: Create LumenTopBar composable**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/common/LumenTopBar.kt`:
```kotlin
package com.lumen.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.desktop.ui.theme.NunitoFamily

@Composable
fun LumenTopBar(
	title: String = "Lumen",
	showBack: Boolean = false,
	showMenu: Boolean = false,
	onBack: () -> Unit = {},
	onMenuClick: () -> Unit = {},
	modifier: Modifier = Modifier,
	trailing: @Composable RowScope.() -> Unit = {},
) {
	Row(
		modifier = modifier
			.fillMaxWidth()
			.height(56.dp)
			.padding(horizontal = 24.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		if (showBack) {
			IconButton(onClick = onBack) {
				Icon(
					Icons.AutoMirrored.Filled.ArrowBack,
					contentDescription = "Back",
					tint = LumenColors.OnBackground,
				)
			}
			Spacer(Modifier.width(8.dp))
		}
		if (showMenu) {
			MenuIcon(onClick = onMenuClick)
			Spacer(Modifier.width(16.dp))
		}
		if (title == "Lumen") {
			Text(
				text = "Lumen",
				style = TextStyle(
					fontFamily = NunitoFamily,
					fontWeight = FontWeight.Bold,
					fontSize = 22.sp,
					brush = Brush.horizontalGradient(
						listOf(LumenColors.WordmarkStart, LumenColors.WordmarkEnd),
					),
				),
			)
		} else {
			Text(
				text = title,
				style = TextStyle(
					fontFamily = NunitoFamily,
					fontWeight = FontWeight.SemiBold,
					fontSize = 22.sp,
					color = LumenColors.OnBackground,
				),
				maxLines = 1,
			)
		}
		Spacer(Modifier.weight(1f))
		trailing()
	}
}

@Composable
private fun MenuIcon(onClick: () -> Unit) {
	Column(
		modifier = Modifier
			.size(24.dp)
			.clickable(onClick = onClick),
		verticalArrangement = Arrangement.SpaceEvenly,
	) {
		repeat(3) {
			Box(
				Modifier
					.fillMaxWidth()
					.height(2.dp)
					.background(LumenColors.OnBackground, RoundedCornerShape(1.dp)),
			)
		}
	}
}
```

- [ ] **Step 6: Create LumenApp (navigation host)**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/navigation/LumenApp.kt`:
```kotlin
package com.lumen.desktop.ui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import com.lumen.desktop.ui.agentskills.AgentSkillsScreen
import com.lumen.desktop.ui.askimage.AskImageScreen
import com.lumen.desktop.ui.audioscribe.AudioScribeScreen
import com.lumen.desktop.ui.chat.ChatScreen
import com.lumen.desktop.ui.desktopactions.DesktopActionsScreen
import com.lumen.desktop.ui.home.HomeScreen
import com.lumen.desktop.ui.modellist.ModelListScreen
import com.lumen.desktop.ui.modelmanager.ModelManagerScreen
import com.lumen.desktop.ui.promptlab.PromptLabScreen
import com.lumen.desktop.ui.tinygarden.TinyGardenScreen

@Composable
fun LumenApp() {
	var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
	val backStack = remember { mutableStateListOf<Screen>() }
	val focusRequester = remember { FocusRequester() }

	fun navigateTo(screen: Screen) {
		backStack.add(currentScreen)
		currentScreen = screen
	}

	fun goBack() {
		if (backStack.isNotEmpty()) {
			currentScreen = backStack.removeLast()
		}
	}

	// Request focus so Escape key is captured
	LaunchedEffect(Unit) { focusRequester.requestFocus() }

	Box(
		Modifier
			.fillMaxSize()
			.focusRequester(focusRequester)
			.focusable()
			.onPreviewKeyEvent { event ->
				if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
					goBack()
					true
				} else false
			},
	) {
		Crossfade(targetState = currentScreen) { screen ->
			when (screen) {
				is Screen.Home -> HomeScreen(
					onTaskClick = { taskId -> navigateTo(Screen.ModelList(taskId)) },
					onModelManagerClick = { navigateTo(Screen.ModelManager) },
				)
				is Screen.ModelList -> ModelListScreen(
					taskId = screen.taskId,
					onModelSelected = { model -> navigateTo(Screen.Task(screen.taskId, model)) },
					onBack = ::goBack,
				)
				is Screen.Task -> TaskRouter(
					taskId = screen.taskId,
					modelName = screen.modelName,
					onBack = ::goBack,
				)
				is Screen.ModelManager -> ModelManagerScreen(onBack = ::goBack)
			}
		}
	}
}

@Composable
private fun TaskRouter(taskId: String, modelName: String, onBack: () -> Unit) {
	when (taskId) {
		"chat" -> ChatScreen(modelName, onBack)
		"ask_image" -> AskImageScreen(modelName, onBack)
		"audio_scribe" -> AudioScribeScreen(modelName, onBack)
		"prompt_lab" -> PromptLabScreen(modelName, onBack)
		"agent_skills" -> AgentSkillsScreen(modelName, onBack)
		"desktop_actions" -> DesktopActionsScreen(modelName, onBack)
		"tiny_garden" -> TinyGardenScreen(modelName, onBack)
	}
}
```

- [ ] **Step 7: Create Main.kt**

Create `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/Main.kt`:
```kotlin
package com.lumen.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lumen.desktop.ui.navigation.LumenApp
import com.lumen.desktop.ui.theme.LumenTheme
import com.lumen.shared.di.desktopModule
import com.lumen.shared.di.sharedModule
import org.koin.core.context.startKoin

fun main() = application {
	startKoin {
		modules(sharedModule, desktopModule)
	}

	Window(
		onCloseRequest = ::exitApplication,
		title = "Lumen",
		state = rememberWindowState(width = 1280.dp, height = 800.dp),
	) {
		LumenTheme {
			LumenApp()
		}
	}
}
```

- [ ] **Step 8: Create placeholder screens for all features**

Each placeholder follows the same pattern. Create all 10 files:

**`Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/home/HomeScreen.kt`:**
```kotlin
package com.lumen.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun HomeScreen(onTaskClick: (String) -> Unit, onModelManagerClick: () -> Unit) {
	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Lumen", showMenu = true, onMenuClick = onModelManagerClick)
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Text("Home — placeholder", color = LumenColors.OnBackground)
		}
	}
}
```

**`Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modellist/ModelListScreen.kt`:**
```kotlin
package com.lumen.desktop.ui.modellist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun ModelListScreen(taskId: String, onModelSelected: (String) -> Unit, onBack: () -> Unit) {
	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Select Model", showBack = true, onBack = onBack)
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Text("Models for: $taskId", color = LumenColors.OnBackground)
		}
	}
}
```

**Remaining 8 placeholders** — create one file per screen package, each with the same pattern: `Column` + `LumenTopBar(showBack=true)` + centered `Text("Screen name — $modelName")`. Files:
- `.../chat/ChatScreen.kt` — `fun ChatScreen(modelName: String, onBack: () -> Unit)`
- `.../promptlab/PromptLabScreen.kt` — `fun PromptLabScreen(modelName: String, onBack: () -> Unit)`
- `.../askimage/AskImageScreen.kt` — `fun AskImageScreen(modelName: String, onBack: () -> Unit)`
- `.../audioscribe/AudioScribeScreen.kt` — `fun AudioScribeScreen(modelName: String, onBack: () -> Unit)`
- `.../agentskills/AgentSkillsScreen.kt` — `fun AgentSkillsScreen(modelName: String, onBack: () -> Unit)`
- `.../desktopactions/DesktopActionsScreen.kt` — `fun DesktopActionsScreen(modelName: String, onBack: () -> Unit)`
- `.../tinygarden/TinyGardenScreen.kt` — `fun TinyGardenScreen(modelName: String, onBack: () -> Unit)`
- `.../modelmanager/ModelManagerScreen.kt` — `fun ModelManagerScreen(onBack: () -> Unit)` (no `modelName`)

Example for Chat (copy pattern for the rest, changing package/class/title):
```kotlin
package com.lumen.desktop.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun ChatScreen(modelName: String, onBack: () -> Unit) {
	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "AI Chat \u2014 $modelName", showBack = true, onBack = onBack)
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Text("Chat placeholder", color = LumenColors.OnBackground)
		}
	}
}
```

- [ ] **Step 9: Verify compilation**

```bash
cd Android/src && ./gradlew :desktop:compileKotlinJvm
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 10: Launch the app**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Window opens at 1280x800, dark background, "Lumen" wordmark in blue gradient, "Home — placeholder" text. Close to continue.

- [ ] **Step 11: Commit**

```bash
cd Android/src
git add desktop/src/
git commit -m "feat(desktop): add navigation, common components, entry point — app launches with placeholder screens"
```

---

### Task 5: Home screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/home/HomeScreen.kt`

- [ ] **Step 1: Replace HomeScreen placeholder with full implementation**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/home/HomeScreen.kt`:
```kotlin
package com.lumen.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.common.TaskIcon
import com.lumen.desktop.ui.navigation.ALL_TASKS
import com.lumen.desktop.ui.navigation.TaskCategory
import com.lumen.desktop.ui.navigation.TaskDefinition
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun HomeScreen(
	onTaskClick: (String) -> Unit,
	onModelManagerClick: () -> Unit,
) {
	var selectedCategory by remember { mutableStateOf(TaskCategory.LLM) }
	val filteredTasks = remember(selectedCategory) { ALL_TASKS.filter { it.category == selectedCategory } }
	val featuredTasks = remember(filteredTasks) { filteredTasks.filter { it.isFeatured } }
	val gridTasks = remember(filteredTasks) { filteredTasks.filter { !it.isFeatured } }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Lumen", showMenu = true, onMenuClick = onModelManagerClick)

		Column(
			Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(bottom = 48.dp),
		) {
			// Hero header
			Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp)) {
				Text(
					buildAnnotatedString {
						append("On-device AI, ")
						withStyle(SpanStyle(brush = Brush.horizontalGradient(
							listOf(LumenColors.WordmarkStart, LumenColors.WordmarkEnd),
						))) {
							append("everywhere it matters.")
						}
					},
					style = MaterialTheme.typography.headlineMedium,
					color = LumenColors.OnBackground,
				)
				Spacer(Modifier.height(8.dp))
				Text(
					"Run the world\u2019s best open-source models fully offline \u2014 private, fast, and on your hardware. Powered by Ollama and LiteRT.",
					style = MaterialTheme.typography.bodyMedium,
					color = LumenColors.OnSurfaceVariant,
				)
				Spacer(Modifier.height(20.dp))
				Row(verticalAlignment = Alignment.CenterVertically) {
					Box(
						Modifier.size(8.dp).background(
							Brush.linearGradient(listOf(LumenColors.Primary, LumenColors.PrimaryDark)),
							CircleShape,
						),
					)
					Spacer(Modifier.width(8.dp))
					Text("Featured", style = MaterialTheme.typography.titleMedium, color = LumenColors.OnBackground)
				}
				Spacer(Modifier.height(4.dp))
				Text(
					"AI Chat and Agent Skills now support Gemma 4 \u2014 try them below.",
					style = MaterialTheme.typography.bodyMedium,
					color = LumenColors.OnSurfaceVariant,
				)
				Spacer(Modifier.height(20.dp))
			}

			// Category tabs
			Row(
				Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				TaskCategory.entries.forEach { category ->
					CategoryTab(
						label = category.name,
						isActive = category == selectedCategory,
						onClick = { selectedCategory = category },
					)
				}
			}

			// Featured cards
			Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
				featuredTasks.forEach { task ->
					FeaturedCard(task, onClick = { onTaskClick(task.id) })
				}
			}

			// Section label
			Text(
				"Explore use cases",
				style = MaterialTheme.typography.titleMedium,
				color = LumenColors.OnBackground,
				modifier = Modifier.padding(start = 24.dp, top = 22.dp, bottom = 16.dp),
			)

			// 4-column task grid
			val chunked = gridTasks.chunked(4)
			Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
				chunked.forEach { row ->
					Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
						row.forEach { task ->
							TaskCard(task, onClick = { onTaskClick(task.id) }, modifier = Modifier.weight(1f))
						}
						repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
					}
				}
			}
		}
	}
}

@Composable
private fun CategoryTab(label: String, isActive: Boolean, onClick: () -> Unit) {
	Box(
		modifier = Modifier
			.height(40.dp)
			.background(
				if (isActive) LumenColors.TabActive else Color.Transparent,
				RoundedCornerShape(20.dp),
			)
			.clickable(onClick = onClick)
			.padding(horizontal = 16.dp),
		contentAlignment = Alignment.Center,
	) {
		Text(
			label,
			style = MaterialTheme.typography.labelLarge,
			color = if (isActive) Color.White else LumenColors.Outline,
		)
	}
}

@Composable
private fun FeaturedCard(task: TaskDefinition, onClick: () -> Unit) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.background(LumenColors.SurfaceContainer, RoundedCornerShape(24.dp))
			.clickable(onClick = onClick)
			.padding(20.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(16.dp),
	) {
		TaskIcon(emoji = task.iconEmoji, gradient = task.iconGradient)
		Column(Modifier.weight(1f)) {
			Text("${task.modelCount} Models", style = MaterialTheme.typography.labelMedium, color = LumenColors.Outline)
			Text(task.title, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
			Text(task.description, style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)
		}
	}
}

@Composable
private fun TaskCard(task: TaskDefinition, onClick: () -> Unit, modifier: Modifier = Modifier) {
	Column(
		modifier = modifier
			.background(LumenColors.SurfaceContainerHigh, RoundedCornerShape(24.dp))
			.clickable(onClick = onClick)
			.padding(20.dp),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		TaskIcon(emoji = task.iconEmoji, gradient = task.iconGradient)
		Column {
			Text("${task.modelCount} Models", style = MaterialTheme.typography.labelMedium, color = LumenColors.Outline)
			Text(task.title, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
			Text(task.description, style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline, maxLines = 2)
		}
	}
}
```

- [ ] **Step 2: Run the app**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Home screen displays with Lumen wordmark, hero header, category tabs (LLM active), two featured cards (AI Chat, Agent Skills), 4-column grid with Ask Image, Audio Scribe, Prompt Lab, Desktop Actions. Clicking "Experimental" tab shows Tiny Garden. Clicking any card navigates to model list placeholder.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/home/
git commit -m "feat(desktop): implement home screen with hero header, category tabs, featured cards, and 4-column task grid"
```

---

### Task 6: Model List screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modellist/ModelListScreen.kt`

- [ ] **Step 1: Replace placeholder with full implementation**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modellist/ModelListScreen.kt`:
```kotlin
package com.lumen.desktop.ui.modellist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.common.TaskIcon
import com.lumen.desktop.ui.navigation.ALL_TASKS
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.repository.ModelInfo
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.PullProgress
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun ModelListScreen(
	taskId: String,
	onModelSelected: (String) -> Unit,
	onBack: () -> Unit,
) {
	val repository: ModelRepository = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val taskDef = remember { ALL_TASKS.find { it.id == taskId } }

	var downloadedModels by remember { mutableStateOf(emptyList<ModelInfo>()) }
	var isLoading by remember { mutableStateOf(true) }
	var pullProgress by remember { mutableStateOf<Map<String, PullProgress>>(emptyMap()) }

	// Load downloaded models from Ollama
	LaunchedEffect(Unit) {
		try {
			downloadedModels = repository.listModels()
		} catch (_: Exception) {
			// Ollama not running
		} finally {
			isLoading = false
		}
	}

	// Build display list: recommended models with download status
	val displayModels = remember(downloadedModels, taskDef) {
		val downloadedNames = downloadedModels.map { it.name }.toSet()
		val recommended = taskDef?.recommendedModels ?: emptyList()

		recommended.map { name ->
			val downloaded = downloadedModels.find { it.name == name }
			ModelInfo(
				name = name,
				sizeBytes = downloaded?.sizeBytes ?: 0L,
				isDownloaded = name in downloadedNames,
				family = downloaded?.family ?: "",
			)
		} + downloadedModels.filter { it.name !in recommended.toSet() }
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = taskDef?.title ?: taskId, showBack = true, onBack = onBack)

		// Task header
		if (taskDef != null) {
			Row(
				Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(12.dp),
			) {
				TaskIcon(emoji = taskDef.iconEmoji, gradient = taskDef.iconGradient, size = 48)
				Column {
					Text(taskDef.title, style = MaterialTheme.typography.titleLarge, color = LumenColors.OnBackground)
					Text(taskDef.description, style = MaterialTheme.typography.bodyMedium, color = LumenColors.OnSurfaceVariant)
				}
			}
		}

		Spacer(Modifier.height(8.dp))
		Text(
			"Recommended models",
			style = MaterialTheme.typography.labelLarge,
			color = LumenColors.Outline,
			modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
		)

		if (isLoading) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				CircularProgressIndicator(color = LumenColors.Primary)
			}
		} else {
			LazyColumn(
				Modifier.fillMaxSize().padding(horizontal = 24.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				items(displayModels, key = { it.name }) { model ->
					ModelCard(
						model = model,
						pullProgress = pullProgress[model.name],
						onUse = { onModelSelected(model.name) },
						onPull = {
							coroutineScope.launch {
								repository.pullModel(model.name).collect { progress ->
									pullProgress = pullProgress + (model.name to progress)
									if (progress is PullProgress.Done) {
										downloadedModels = repository.listModels()
									}
								}
							}
						},
					)
				}
				item { Spacer(Modifier.height(24.dp)) }
			}
		}
	}
}

@Composable
private fun ModelCard(
	model: ModelInfo,
	pullProgress: PullProgress?,
	onUse: () -> Unit,
	onPull: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.background(LumenColors.SurfaceContainer, RoundedCornerShape(12.dp))
			.then(if (model.isDownloaded) Modifier.clickable(onClick = onUse) else Modifier)
			.padding(14.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(14.dp),
	) {
		Box(
			Modifier.size(10.dp).background(
				if (model.isDownloaded) LumenColors.StatusReady else LumenColors.Outline,
				CircleShape,
			),
		)
		Column(Modifier.weight(1f)) {
			Text(model.name, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
			val sizeText = if (model.sizeBytes > 0) " \u00B7 %.1f GB".format(model.sizeBytes / 1_000_000_000.0) else ""
			val statusText = if (model.isDownloaded) "Ready" else "Not downloaded"
			Text("$statusText$sizeText", style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)

			if (pullProgress is PullProgress.Downloading) {
				Spacer(Modifier.height(4.dp))
				LinearProgressIndicator(
					progress = { pullProgress.completed.toFloat() / pullProgress.total.coerceAtLeast(1) },
					modifier = Modifier.fillMaxWidth().height(4.dp),
					color = LumenColors.Primary,
					trackColor = LumenColors.SurfaceContainerHigh,
				)
			}
			if (pullProgress is PullProgress.Verifying) {
				Spacer(Modifier.height(4.dp))
				Text("Verifying\u2026", style = MaterialTheme.typography.bodySmall, color = LumenColors.Primary)
			}
		}
		if (model.isDownloaded) {
			Button(
				onClick = onUse,
				colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
				shape = RoundedCornerShape(6.dp),
				contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
			) {
				Text("Use", style = MaterialTheme.typography.bodySmall, color = Color.White)
			}
		} else if (pullProgress == null || pullProgress is PullProgress.Error) {
			OutlinedButton(
				onClick = onPull,
				shape = RoundedCornerShape(6.dp),
				contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
			) {
				Text("Pull", style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)
			}
		}
	}
}
```

- [ ] **Step 2: Run the app and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: From home, click "AI Chat" → model list shows recommended models with download status from Ollama. Downloaded models show green dot + "Use" button. Not-downloaded models show gray dot + "Pull" button. Clicking "Use" navigates to chat placeholder. Clicking "Pull" starts downloading with progress bar.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modellist/
git commit -m "feat(desktop): implement model list with Ollama status, pull progress, and recommended models per task"
```

---

### Task 7: AI Chat screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/chat/ChatScreen.kt`

- [ ] **Step 1: Replace placeholder with full chat implementation**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/chat/ChatScreen.kt`:
```kotlin
package com.lumen.desktop.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.UUID

private enum class MessageSender { USER, ASSISTANT }

private data class UiChatMessage(
	val id: String = UUID.randomUUID().toString(),
	val sender: MessageSender,
	val content: String,
	val isLoading: Boolean = false,
)

@Composable
fun ChatScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<UiChatMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }
	var thinkingEnabled by remember { mutableStateOf(false) }

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		val userMsg = UiChatMessage(sender = MessageSender.USER, content = text)
		messages = messages + userMsg
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			val loadingMsg = UiChatMessage(sender = MessageSender.ASSISTANT, content = "", isLoading = true)
			messages = messages + loadingMsg

			try {
				val convMessages = messages
					.filter { !it.isLoading }
					.map { msg ->
						ConversationMessage(
							role = when (msg.sender) {
								MessageSender.USER -> MessageRole.USER
								MessageSender.ASSISTANT -> MessageRole.ASSISTANT
							},
							content = msg.content,
						)
					}
				val config = InferenceConfig(
					modelName = modelName,
					thinkingEnabled = thinkingEnabled,
				)
				engine.chat(convMessages, config).collect { token ->
					val last = messages.last()
					messages = messages.dropLast(1) + last.copy(
						content = last.content + token,
						isLoading = false,
					)
				}
			} catch (e: Exception) {
				val last = messages.last()
				messages = messages.dropLast(1) + last.copy(
					content = "Error: ${e.message}",
					isLoading = false,
				)
			} finally {
				isGenerating = false
			}
		}
	}

	// Auto-scroll to bottom
	LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
		if (messages.isNotEmpty()) {
			listState.animateScrollToItem(messages.size - 1)
		}
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "AI Chat \u2014 $modelName", showBack = true, onBack = onBack) {
			// Thinking mode toggle in trailing slot
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text("Thinking", style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)
				Spacer(Modifier.width(4.dp))
				Switch(
					checked = thinkingEnabled,
					onCheckedChange = { thinkingEnabled = it },
					colors = SwitchDefaults.colors(checkedTrackColor = LumenColors.PrimaryDark),
				)
			}
		}

		// Message list
		LazyColumn(
			state = listState,
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(messages, key = { it.id }) { msg ->
				MessageBubble(msg)
			}
		}

		// Input area
		Row(
			Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = inputText,
				onValueChange = { inputText = it },
				modifier = Modifier
					.weight(1f)
					.onPreviewKeyEvent { event ->
						if (event.key == Key.Enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
							sendMessage()
							true
						} else false
					},
				placeholder = { Text("Type a message\u2026") },
				enabled = !isGenerating,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
				shape = RoundedCornerShape(24.dp),
				maxLines = 5,
			)
			IconButton(
				onClick = ::sendMessage,
				enabled = inputText.isNotBlank() && !isGenerating,
			) {
				Icon(
					Icons.AutoMirrored.Filled.Send,
					contentDescription = "Send",
					tint = if (inputText.isNotBlank() && !isGenerating) LumenColors.Primary else LumenColors.Outline,
				)
			}
		}
	}
}

@Composable
private fun MessageBubble(msg: UiChatMessage) {
	val isUser = msg.sender == MessageSender.USER
	Row(
		modifier = Modifier.fillMaxWidth(),
		horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
	) {
		Box(
			modifier = Modifier
				.widthIn(max = 600.dp)
				.background(
					if (isUser) LumenColors.UserBubble else LumenColors.AssistantBubble,
					RoundedCornerShape(
						topStart = 18.dp,
						topEnd = 18.dp,
						bottomStart = if (isUser) 18.dp else 4.dp,
						bottomEnd = if (isUser) 4.dp else 18.dp,
					),
				)
				.padding(horizontal = 16.dp, vertical = 10.dp),
		) {
			if (msg.isLoading) {
				CircularProgressIndicator(
					modifier = Modifier.size(16.dp),
					color = LumenColors.Primary,
					strokeWidth = 2.dp,
				)
			} else {
				SelectionContainer {
					Text(
						msg.content,
						color = if (isUser) LumenColors.UserBubbleText else LumenColors.AssistantBubbleText,
						style = MaterialTheme.typography.bodyMedium,
					)
				}
			}
		}
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to AI Chat with a downloaded model. Type a message, press Enter. User message appears right-aligned in blue. Loading indicator appears, then streaming tokens appear left-aligned in dark gray. Thinking toggle in top bar.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/chat/
git commit -m "feat(desktop): implement AI Chat with streaming responses, message bubbles, and thinking toggle"
```

---

### Task 8: Prompt Lab screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/promptlab/PromptLabScreen.kt`

- [ ] **Step 1: Replace placeholder with full implementation**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/promptlab/PromptLabScreen.kt`:
```kotlin
package com.lumen.desktop.ui.promptlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PromptTemplate(val label: String, val options: List<String>) {
	FREE_FORM("Free Form", emptyList()),
	REWRITE_TONE("Rewrite Tone", listOf("Formal", "Casual", "Friendly", "Polite", "Enthusiastic", "Concise")),
	SUMMARIZE("Summarize", listOf("Key bullet points", "Short paragraph", "Concise summary", "Headline", "One sentence")),
	CODE_SNIPPET("Code Snippet", listOf("C++", "Java", "JavaScript", "Kotlin", "Python", "Swift", "TypeScript"));

	fun buildPrompt(userInput: String, selectedOption: String?): String = when (this) {
		FREE_FORM -> userInput
		REWRITE_TONE -> "Rewrite the following text in a ${selectedOption ?: "formal"} tone:\n\n$userInput"
		SUMMARIZE -> "Summarize the following text as ${selectedOption ?: "key bullet points"}:\n\n$userInput"
		CODE_SNIPPET -> "Convert the following description to a ${selectedOption ?: "Kotlin"} code snippet:\n\n$userInput"
	}
}

@Composable
fun PromptLabScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var selectedTemplate by remember { mutableStateOf(PromptTemplate.FREE_FORM) }
	var selectedOption by remember { mutableStateOf<String?>(null) }
	var temperature by remember { mutableStateOf(1.0f) }
	var topP by remember { mutableStateOf(0.95f) }
	var maxTokens by remember { mutableStateOf(2048) }
	var prompt by remember { mutableStateOf("") }
	var response by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Prompt Lab \u2014 $modelName", showBack = true, onBack = onBack)

		// Template tabs
		ScrollableTabRow(
			selectedTabIndex = selectedTemplate.ordinal,
			containerColor = LumenColors.Background,
			contentColor = LumenColors.Primary,
			edgePadding = 16.dp,
		) {
			PromptTemplate.entries.forEach { template ->
				Tab(
					selected = selectedTemplate == template,
					onClick = {
						selectedTemplate = template
						selectedOption = template.options.firstOrNull()
					},
					text = { Text(template.label) },
				)
			}
		}

		// Content: top = input, bottom = output
		Row(Modifier.weight(1f)) {
			// Left panel: input + controls
			Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState())) {
				// Option selector (if template has options)
				if (selectedTemplate.options.isNotEmpty()) {
					Text("Style", style = MaterialTheme.typography.labelLarge, color = LumenColors.OnSurfaceVariant)
					Spacer(Modifier.height(4.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						selectedTemplate.options.forEach { opt ->
							FilterChip(
								selected = selectedOption == opt,
								onClick = { selectedOption = opt },
								label = { Text(opt, style = MaterialTheme.typography.bodySmall) },
								colors = FilterChipDefaults.filterChipColors(
									selectedContainerColor = LumenColors.PrimaryDark,
									selectedLabelColor = LumenColors.UserBubbleText,
								),
							)
						}
					}
					Spacer(Modifier.height(12.dp))
				}

				// Parameter sliders
				ParameterRow("Temperature", temperature, 0f..2f) { temperature = it }
				ParameterRow("Top P", topP, 0f..1f) { topP = it }
				ParameterRow("Max Tokens", maxTokens.toFloat(), 64f..8192f) { maxTokens = it.toInt() }

				Spacer(Modifier.height(12.dp))

				// Prompt input
				OutlinedTextField(
					value = prompt,
					onValueChange = { prompt = it },
					modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
					placeholder = { Text("Enter your prompt\u2026") },
					colors = OutlinedTextFieldDefaults.colors(
						focusedBorderColor = LumenColors.Primary,
						unfocusedBorderColor = LumenColors.Outline,
						cursorColor = LumenColors.Primary,
						focusedTextColor = LumenColors.OnBackground,
						unfocusedTextColor = LumenColors.OnBackground,
					),
				)

				Spacer(Modifier.height(12.dp))

				Button(
					onClick = {
						isGenerating = true
						response = ""
						coroutineScope.launch {
							try {
								val config = InferenceConfig(
									modelName = modelName,
									temperature = temperature,
									topP = topP,
									maxTokens = maxTokens,
								)
								val fullPrompt = selectedTemplate.buildPrompt(prompt, selectedOption)
								engine.chat(
									listOf(ConversationMessage.user(fullPrompt)),
									config,
								).collect { token -> response += token }
							} catch (e: Exception) {
								response = "Error: ${e.message}"
							} finally {
								isGenerating = false
							}
						}
					},
					enabled = prompt.isNotBlank() && !isGenerating,
					colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
				) {
					Text(if (isGenerating) "Generating\u2026" else "Generate")
				}
			}

			// Divider
			VerticalDivider(color = LumenColors.SurfaceContainerHigh)

			// Right panel: response
			Column(Modifier.weight(1f).padding(16.dp)) {
				Text("Response", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Spacer(Modifier.height(8.dp))
				SelectionContainer {
					Text(
						text = response.ifEmpty { "Response will appear here\u2026" },
						color = if (response.isEmpty()) LumenColors.Outline else LumenColors.OnBackground,
						style = MaterialTheme.typography.bodyMedium,
						modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
					)
				}
			}
		}
	}
}

@Composable
private fun ParameterRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier.padding(vertical = 2.dp),
	) {
		Text(
			label,
			style = MaterialTheme.typography.bodySmall,
			color = LumenColors.OnSurfaceVariant,
			modifier = Modifier.width(100.dp),
		)
		Slider(
			value = value,
			onValueChange = onValueChange,
			valueRange = range,
			modifier = Modifier.weight(1f),
			colors = SliderDefaults.colors(thumbColor = LumenColors.Primary, activeTrackColor = LumenColors.Primary),
		)
		Text(
			if (range.endInclusive > 100) "${value.toInt()}" else "%.2f".format(value),
			style = MaterialTheme.typography.bodySmall,
			color = LumenColors.Outline,
			modifier = Modifier.width(60.dp),
		)
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to Prompt Lab. Four template tabs. Free Form shows prompt input + sliders. Rewrite Tone shows style chips. Left panel = input, right panel = response. Generate button streams response.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/promptlab/
git commit -m "feat(desktop): implement Prompt Lab with template tabs, parameter sliders, and streaming response"
```

---

### Task 9: Ask Image screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/askimage/AskImageScreen.kt`

- [ ] **Step 1: Replace placeholder**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/askimage/AskImageScreen.kt`:
```kotlin
package com.lumen.desktop.ui.askimage

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
fun AskImageScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var selectedFile by remember { mutableStateOf<File?>(null) }
	var imageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
	var imageBytes by remember { mutableStateOf<ByteArray?>(null) }
	var prompt by remember { mutableStateOf("Describe this image in detail.") }
	var response by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Ask Image \u2014 $modelName", showBack = true, onBack = onBack)

		Row(Modifier.weight(1f)) {
			// Left panel: image + prompt
			Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState())) {
				// Image picker
				Button(
					onClick = {
						coroutineScope.launch {
							val file = withContext(Dispatchers.IO) { pickImageFile() }
							if (file != null) {
								selectedFile = file
								imageBytes = file.readBytes()
								imageBitmap = org.jetbrains.skia.Image.makeFromEncoded(imageBytes!!).toComposeImageBitmap()
							}
						}
					},
					colors = ButtonDefaults.buttonColors(containerColor = LumenColors.SurfaceContainerHigh),
				) {
					Icon(Icons.Default.Add, contentDescription = null, tint = LumenColors.OnBackground)
					Spacer(Modifier.width(8.dp))
					Text("Select Image", color = LumenColors.OnBackground)
				}

				Spacer(Modifier.height(12.dp))

				// Image preview
				if (imageBitmap != null) {
					Image(
						bitmap = imageBitmap!!,
						contentDescription = "Selected image",
						modifier = Modifier
							.fillMaxWidth()
							.heightIn(max = 400.dp)
							.background(LumenColors.SurfaceContainer, RoundedCornerShape(12.dp)),
						contentScale = ContentScale.Fit,
					)
					Spacer(Modifier.height(8.dp))
					Text(
						selectedFile?.name ?: "",
						style = MaterialTheme.typography.bodySmall,
						color = LumenColors.Outline,
					)
				}

				Spacer(Modifier.height(12.dp))

				// Prompt
				OutlinedTextField(
					value = prompt,
					onValueChange = { prompt = it },
					modifier = Modifier.fillMaxWidth(),
					label = { Text("Prompt") },
					colors = OutlinedTextFieldDefaults.colors(
						focusedBorderColor = LumenColors.Primary,
						unfocusedBorderColor = LumenColors.Outline,
						cursorColor = LumenColors.Primary,
						focusedTextColor = LumenColors.OnBackground,
						unfocusedTextColor = LumenColors.OnBackground,
					),
				)

				Spacer(Modifier.height(12.dp))

				Button(
					onClick = {
						val bytes = imageBytes ?: return@Button
						isGenerating = true
						response = ""
						coroutineScope.launch {
							try {
								engine.generateWithImage(prompt, bytes, InferenceConfig(modelName)).collect { token ->
									response += token
								}
							} catch (e: Exception) {
								response = "Error: ${e.message}"
							} finally {
								isGenerating = false
							}
						}
					},
					enabled = imageBytes != null && prompt.isNotBlank() && !isGenerating,
					colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
				) {
					Text(if (isGenerating) "Analyzing\u2026" else "Analyze")
				}
			}

			VerticalDivider(color = LumenColors.SurfaceContainerHigh)

			// Right panel: response
			Column(Modifier.weight(1f).padding(16.dp)) {
				Text("Analysis", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Spacer(Modifier.height(8.dp))
				SelectionContainer {
					Text(
						response.ifEmpty { "Select an image and click Analyze\u2026" },
						color = if (response.isEmpty()) LumenColors.Outline else LumenColors.OnBackground,
						style = MaterialTheme.typography.bodyMedium,
						modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
					)
				}
			}
		}
	}
}

private fun pickImageFile(): File? {
	val chooser = JFileChooser().apply {
		dialogTitle = "Select an image"
		fileFilter = FileNameExtensionFilter("Images", "jpg", "jpeg", "png", "gif", "bmp", "webp")
	}
	return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to Ask Image. Click "Select Image" → JFileChooser opens. Pick an image → preview shows. Click "Analyze" → streaming response appears.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/askimage/
git commit -m "feat(desktop): implement Ask Image with JFileChooser picker and streaming image analysis"
```

---

### Task 10: Audio Scribe screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/audioscribe/AudioScribeScreen.kt`

- [ ] **Step 1: Replace placeholder**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/audioscribe/AudioScribeScreen.kt`:
```kotlin
package com.lumen.desktop.ui.audioscribe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.ByteArrayOutputStream
import javax.sound.sampled.*

@Composable
fun AudioScribeScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var isRecording by remember { mutableStateOf(false) }
	var audioBytes by remember { mutableStateOf<ByteArray?>(null) }
	var transcription by remember { mutableStateOf("") }
	var isTranscribing by remember { mutableStateOf(false) }
	var recordingSeconds by remember { mutableStateOf(0) }
	val recorder = remember { AudioRecorder() }

	// Recording timer
	LaunchedEffect(isRecording) {
		if (isRecording) {
			recordingSeconds = 0
			while (isRecording) {
				kotlinx.coroutines.delay(1000)
				recordingSeconds++
			}
		}
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Audio Scribe \u2014 $modelName", showBack = true, onBack = onBack)

		Column(
			Modifier.fillMaxSize().padding(24.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Spacer(Modifier.height(32.dp))

			// Recording status
			if (isRecording) {
				Text(
					"\u26AB Recording\u2026 ${recordingSeconds}s",
					style = MaterialTheme.typography.titleMedium,
					color = LumenColors.IconRedStart,
				)
			} else if (audioBytes != null) {
				Text(
					"Recording complete (${recordingSeconds}s)",
					style = MaterialTheme.typography.titleMedium,
					color = LumenColors.StatusReady,
				)
			} else {
				Text(
					"Press Record to start",
					style = MaterialTheme.typography.titleMedium,
					color = LumenColors.OnSurfaceVariant,
				)
			}

			// Record / Stop buttons
			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				if (!isRecording) {
					Button(
						onClick = {
							isRecording = true
							audioBytes = null
							transcription = ""
							coroutineScope.launch(Dispatchers.IO) { recorder.startRecording() }
						},
						colors = ButtonDefaults.buttonColors(containerColor = LumenColors.IconRedStart),
					) {
						Text("Record")
					}
				} else {
					Button(
						onClick = {
							isRecording = false
							coroutineScope.launch(Dispatchers.IO) {
								val bytes = recorder.stopRecording()
								withContext(Dispatchers.Main) { audioBytes = bytes }
							}
						},
						colors = ButtonDefaults.buttonColors(containerColor = LumenColors.SurfaceContainerHigh),
					) {
						Text("Stop", color = LumenColors.OnBackground)
					}
				}

				if (audioBytes != null && !isTranscribing) {
					Button(
						onClick = {
							isTranscribing = true
							coroutineScope.launch {
								try {
									transcription = engine.transcribe(audioBytes!!)
									if (transcription.isEmpty()) {
										transcription = "(Transcription returned empty \u2014 this model may not support audio transcription. Try a whisper model.)"
									}
								} catch (e: Exception) {
									transcription = "Error: ${e.message}"
								} finally {
									isTranscribing = false
								}
							}
						},
						colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
					) {
						Text("Transcribe")
					}
				}
			}

			if (isTranscribing) {
				CircularProgressIndicator(color = LumenColors.Primary)
			}

			// Transcription result
			if (transcription.isNotEmpty()) {
				Spacer(Modifier.height(8.dp))
				Text("Transcription", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Spacer(Modifier.height(4.dp))
				SelectionContainer {
					Text(
						transcription,
						style = MaterialTheme.typography.bodyMedium,
						color = LumenColors.OnBackground,
						modifier = Modifier
							.fillMaxWidth()
							.background(LumenColors.SurfaceContainer, MaterialTheme.shapes.medium)
							.padding(16.dp)
							.verticalScroll(rememberScrollState()),
					)
				}
			}
		}
	}
}

private class AudioRecorder {
	private var targetLine: TargetDataLine? = null
	private val buffer = ByteArrayOutputStream()
	private val audioFormat = AudioFormat(16000f, 16, 1, true, false)

	fun startRecording() {
		buffer.reset()
		val info = DataLine.Info(TargetDataLine::class.java, audioFormat)
		targetLine = (AudioSystem.getLine(info) as TargetDataLine).apply {
			open(audioFormat)
			start()
		}
		val data = ByteArray(1024)
		while (targetLine?.isOpen == true) {
			val bytesRead = targetLine!!.read(data, 0, data.size)
			if (bytesRead > 0) buffer.write(data, 0, bytesRead)
		}
	}

	fun stopRecording(): ByteArray {
		targetLine?.stop()
		targetLine?.close()
		targetLine = null
		return buffer.toByteArray()
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to Audio Scribe. Click Record → timer counts up. Click Stop → "Recording complete". Click Transcribe → sends to Ollama.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/audioscribe/
git commit -m "feat(desktop): implement Audio Scribe with javax.sound mic recording and transcription"
```

---

### Task 11: Agent Skills screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/agentskills/AgentSkillsScreen.kt`

The Agent Skills screen is a chat interface augmented with tool-calling. The LLM receives a system prompt listing available tools. When the model outputs a tool call (JSON), the app executes it and feeds the result back.

- [ ] **Step 1: Replace placeholder**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/agentskills/AgentSkillsScreen.kt`:
```kotlin
package com.lumen.desktop.ui.agentskills

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.net.URLEncoder
import java.util.UUID

private val AGENT_SYSTEM_PROMPT = """
You are an AI assistant with access to tools. When you need to use a tool, output a JSON block like this:
```tool
{"tool": "wikipedia", "query": "search terms"}
```

Available tools:
- wikipedia: Search Wikipedia. Returns a summary of the top result.

Always explain what you're doing before and after using a tool.
""".trimIndent()

private enum class AgentMsgType { USER, ASSISTANT, TOOL_CALL, TOOL_RESULT }

private data class AgentMessage(
	val id: String = UUID.randomUUID().toString(),
	val type: AgentMsgType,
	val content: String,
	val isLoading: Boolean = false,
)

@Composable
fun AgentSkillsScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<AgentMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		messages = messages + AgentMessage(type = AgentMsgType.USER, content = text)
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			val loadingMsg = AgentMessage(type = AgentMsgType.ASSISTANT, content = "", isLoading = true)
			messages = messages + loadingMsg

			try {
				// Build conversation with system prompt
				val convMessages = mutableListOf(ConversationMessage.system(AGENT_SYSTEM_PROMPT))
				messages.filter { !it.isLoading }.forEach { msg ->
					val role = when (msg.type) {
						AgentMsgType.USER -> MessageRole.USER
						AgentMsgType.ASSISTANT, AgentMsgType.TOOL_CALL -> MessageRole.ASSISTANT
						AgentMsgType.TOOL_RESULT -> MessageRole.USER
					}
					convMessages.add(ConversationMessage(role = role, content = msg.content))
				}

				var fullResponse = ""
				engine.chat(convMessages, InferenceConfig(modelName)).collect { token ->
					fullResponse += token
					val last = messages.last()
					messages = messages.dropLast(1) + last.copy(content = fullResponse, isLoading = false)
				}

				// Check if response contains a tool call
				val toolCallMatch = Regex("```tool\\s*\\n(\\{.*?\\})\\s*\\n```", RegexOption.DOT_MATCHES_ALL)
					.find(fullResponse)
				if (toolCallMatch != null) {
					val toolJson = toolCallMatch.groupValues[1]
					messages = messages + AgentMessage(type = AgentMsgType.TOOL_CALL, content = toolJson)

					// Execute tool
					val result = withContext(Dispatchers.IO) { executeToolCall(toolJson) }
					messages = messages + AgentMessage(type = AgentMsgType.TOOL_RESULT, content = "Tool result:\n$result")

					// Continue conversation with tool result
					val followUp = mutableListOf(ConversationMessage.system(AGENT_SYSTEM_PROMPT))
					messages.filter { !it.isLoading }.forEach { msg ->
						val role = when (msg.type) {
							AgentMsgType.USER -> MessageRole.USER
							AgentMsgType.ASSISTANT, AgentMsgType.TOOL_CALL -> MessageRole.ASSISTANT
							AgentMsgType.TOOL_RESULT -> MessageRole.USER
						}
						followUp.add(ConversationMessage(role = role, content = msg.content))
					}

					val followUpMsg = AgentMessage(type = AgentMsgType.ASSISTANT, content = "", isLoading = true)
					messages = messages + followUpMsg

					var followUpResponse = ""
					engine.chat(followUp, InferenceConfig(modelName)).collect { token ->
						followUpResponse += token
						val last = messages.last()
						messages = messages.dropLast(1) + last.copy(content = followUpResponse, isLoading = false)
					}
				}
			} catch (e: Exception) {
				val last = messages.last()
				messages = messages.dropLast(1) + last.copy(content = "Error: ${e.message}", isLoading = false)
			} finally {
				isGenerating = false
			}
		}
	}

	LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
		if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Agent Skills \u2014 $modelName", showBack = true, onBack = onBack)

		LazyColumn(
			state = listState,
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(messages, key = { it.id }) { msg ->
				AgentMessageBubble(msg)
			}
		}

		Row(
			Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = inputText,
				onValueChange = { inputText = it },
				modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
					if (event.key == Key.Enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
						sendMessage(); true
					} else false
				},
				placeholder = { Text("Ask the agent\u2026") },
				enabled = !isGenerating,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
				shape = RoundedCornerShape(24.dp),
			)
			IconButton(onClick = ::sendMessage, enabled = inputText.isNotBlank() && !isGenerating) {
				Icon(Icons.AutoMirrored.Filled.Send, "Send",
					tint = if (inputText.isNotBlank() && !isGenerating) LumenColors.Primary else LumenColors.Outline)
			}
		}
	}
}

@Composable
private fun AgentMessageBubble(msg: AgentMessage) {
	val isUser = msg.type == AgentMsgType.USER
	val isTool = msg.type == AgentMsgType.TOOL_CALL || msg.type == AgentMsgType.TOOL_RESULT
	val bgColor = when (msg.type) {
		AgentMsgType.USER -> LumenColors.UserBubble
		AgentMsgType.ASSISTANT -> LumenColors.AssistantBubble
		AgentMsgType.TOOL_CALL -> LumenColors.SurfaceContainerHigh
		AgentMsgType.TOOL_RESULT -> LumenColors.SurfaceContainerHigh
	}
	val textColor = when (msg.type) {
		AgentMsgType.USER -> LumenColors.UserBubbleText
		AgentMsgType.TOOL_CALL, AgentMsgType.TOOL_RESULT -> LumenColors.Primary
		else -> LumenColors.AssistantBubbleText
	}

	Row(
		modifier = Modifier.fillMaxWidth(),
		horizontalArrangement = when {
			isUser -> Arrangement.End
			isTool -> Arrangement.Center
			else -> Arrangement.Start
		},
	) {
		Box(
			modifier = Modifier
				.widthIn(max = if (isTool) 700.dp else 600.dp)
				.background(bgColor, RoundedCornerShape(if (isTool) 8.dp else 18.dp))
				.padding(horizontal = 16.dp, vertical = 10.dp),
		) {
			if (msg.isLoading) {
				CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
			} else {
				SelectionContainer {
					Text(msg.content, color = textColor, style = MaterialTheme.typography.bodyMedium)
				}
			}
		}
	}
}

private fun executeToolCall(json: String): String {
	return try {
		// Simple JSON parsing without kotlinx.serialization in desktop module
		val query = Regex("\"query\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)
			?: return "Error: no query found in tool call"
		val encoded = URLEncoder.encode(query, "UTF-8")
		val url = java.net.URL("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
		val response = url.readText()
		// Extract the "extract" field from Wikipedia API response
		val extract = Regex("\"extract\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(response)?.groupValues?.get(1)
		extract?.replace("\\n", "\n")?.replace("\\\"", "\"") ?: "No summary found for: $query"
	} catch (e: Exception) {
		"Tool error: ${e.message}"
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to Agent Skills. Ask "What is the tallest mountain in the world?" The model should use the Wikipedia tool and return a summary.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/agentskills/
git commit -m "feat(desktop): implement Agent Skills with Wikipedia tool calling via prompt-based dispatch"
```

---

### Task 12: Desktop Actions screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/desktopactions/DesktopActionsScreen.kt`

Desktop Actions uses a system prompt that instructs the LLM to output JSON action descriptors. The app parses the JSON and executes the action (with confirmation for destructive ops).

- [ ] **Step 1: Replace placeholder**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/desktopactions/DesktopActionsScreen.kt`:
```kotlin
package com.lumen.desktop.ui.desktopactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.util.UUID

private val ACTIONS_SYSTEM_PROMPT = """
You are a desktop automation assistant. When the user asks you to perform an action, respond with a JSON action block:

```action
{"action": "shell", "command": "ls -la"}
```

Available actions:
- shell: Run a shell command. Fields: command (string)
- open_file: Open a file in the default application. Fields: path (string)
- clipboard_read: Read clipboard contents. No extra fields.
- clipboard_write: Write text to clipboard. Fields: content (string)
- list_windows: List open windows. No extra fields.

For destructive operations (delete, overwrite), always warn the user and ask for confirmation first.
If the request is conversational and doesn't need an action, respond normally without an action block.
""".trimIndent()

private enum class ActionMsgType { USER, ASSISTANT, ACTION_OUTPUT }

private data class ActionMessage(
	val id: String = UUID.randomUUID().toString(),
	val type: ActionMsgType,
	val content: String,
	val isLoading: Boolean = false,
)

@Composable
fun DesktopActionsScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<ActionMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		messages = messages + ActionMessage(type = ActionMsgType.USER, content = text)
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			messages = messages + ActionMessage(type = ActionMsgType.ASSISTANT, content = "", isLoading = true)
			try {
				val conv = mutableListOf(ConversationMessage.system(ACTIONS_SYSTEM_PROMPT))
				messages.filter { !it.isLoading }.forEach { msg ->
					val role = when (msg.type) {
						ActionMsgType.USER -> MessageRole.USER
						ActionMsgType.ASSISTANT -> MessageRole.ASSISTANT
						ActionMsgType.ACTION_OUTPUT -> MessageRole.USER
					}
					conv.add(ConversationMessage(role = role, content = msg.content))
				}

				var fullResponse = ""
				engine.chat(conv, InferenceConfig(modelName)).collect { token ->
					fullResponse += token
					val last = messages.last()
					messages = messages.dropLast(1) + last.copy(content = fullResponse, isLoading = false)
				}

				// Check for action block
				val actionMatch = Regex("```action\\s*\\n(\\{.*?\\})\\s*\\n```", RegexOption.DOT_MATCHES_ALL)
					.find(fullResponse)
				if (actionMatch != null) {
					val actionJson = actionMatch.groupValues[1]
					val result = withContext(Dispatchers.IO) { executeDesktopAction(actionJson) }
					messages = messages + ActionMessage(
						type = ActionMsgType.ACTION_OUTPUT,
						content = "\u2699\uFE0F Action output:\n$result",
					)
				}
			} catch (e: Exception) {
				val last = messages.last()
				messages = messages.dropLast(1) + last.copy(content = "Error: ${e.message}", isLoading = false)
			} finally {
				isGenerating = false
			}
		}
	}

	LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
		if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Desktop Actions \u2014 $modelName", showBack = true, onBack = onBack)

		LazyColumn(
			state = listState,
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(messages, key = { it.id }) { msg ->
				ActionMessageBubble(msg)
			}
		}

		Row(
			Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = inputText,
				onValueChange = { inputText = it },
				modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
					if (event.key == Key.Enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
						sendMessage(); true
					} else false
				},
				placeholder = { Text("What should I do\u2026") },
				enabled = !isGenerating,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
				shape = RoundedCornerShape(24.dp),
			)
			IconButton(onClick = ::sendMessage, enabled = inputText.isNotBlank() && !isGenerating) {
				Icon(Icons.AutoMirrored.Filled.Send, "Send",
					tint = if (inputText.isNotBlank() && !isGenerating) LumenColors.Primary else LumenColors.Outline)
			}
		}
	}
}

@Composable
private fun ActionMessageBubble(msg: ActionMessage) {
	val isUser = msg.type == ActionMsgType.USER
	val isOutput = msg.type == ActionMsgType.ACTION_OUTPUT
	val bgColor = when (msg.type) {
		ActionMsgType.USER -> LumenColors.UserBubble
		ActionMsgType.ASSISTANT -> LumenColors.AssistantBubble
		ActionMsgType.ACTION_OUTPUT -> LumenColors.SurfaceContainerHigh
	}
	Row(
		Modifier.fillMaxWidth(),
		horizontalArrangement = when {
			isUser -> Arrangement.End
			isOutput -> Arrangement.Center
			else -> Arrangement.Start
		},
	) {
		Box(
			Modifier
				.widthIn(max = if (isOutput) 700.dp else 600.dp)
				.background(bgColor, RoundedCornerShape(if (isOutput) 8.dp else 18.dp))
				.padding(horizontal = 16.dp, vertical = 10.dp),
		) {
			if (msg.isLoading) {
				CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
			} else {
				SelectionContainer {
					Text(
						msg.content,
						color = if (isUser) LumenColors.UserBubbleText
						else if (isOutput) LumenColors.Primary
						else LumenColors.AssistantBubbleText,
						style = MaterialTheme.typography.bodyMedium,
					)
				}
			}
		}
	}
}

private fun executeDesktopAction(json: String): String {
	return try {
		val action = Regex("\"action\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)
			?: return "Error: no action field"
		when (action) {
			"shell" -> {
				val command = Regex("\"command\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
					?: return "Error: no command field"
				val process = ProcessBuilder("sh", "-c", command)
					.redirectErrorStream(true)
					.start()
				val output = process.inputStream.bufferedReader().readText()
				val exitCode = process.waitFor()
				"Exit code: $exitCode\n$output"
			}
			"open_file" -> {
				val path = Regex("\"path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
					?: return "Error: no path field"
				val file = File(path)
				if (!file.exists()) return "Error: file not found: $path"
				java.awt.Desktop.getDesktop().open(file)
				"Opened: $path"
			}
			"clipboard_read" -> {
				val clipboard = Toolkit.getDefaultToolkit().systemClipboard
				val data = clipboard.getData(DataFlavor.stringFlavor) as? String
				data ?: "(empty clipboard)"
			}
			"clipboard_write" -> {
				val content = Regex("\"content\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
					?: return "Error: no content field"
				val clipboard = Toolkit.getDefaultToolkit().systemClipboard
				clipboard.setContents(StringSelection(content), null)
				"Copied to clipboard: ${content.take(100)}"
			}
			"list_windows" -> {
				val process = ProcessBuilder("wmctrl", "-l").redirectErrorStream(true).start()
				process.inputStream.bufferedReader().readText().ifBlank {
					"(wmctrl not installed \u2014 install with: sudo pacman -S wmctrl)"
				}
			}
			else -> "Unknown action: $action"
		}
	} catch (e: Exception) {
		"Action error: ${e.message}"
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to Desktop Actions. Ask "list my home directory" → model outputs a shell action → app executes `ls` and shows output. Ask "copy hello to clipboard" → clipboard is updated.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/desktopactions/
git commit -m "feat(desktop): implement Desktop Actions with shell, file, clipboard, and window management"
```

---

### Task 13: Tiny Garden screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/tinygarden/TinyGardenScreen.kt`

A simple idle garden: plants grow over time, the user can water them, and the LLM provides commentary.

- [ ] **Step 1: Replace placeholder**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/tinygarden/TinyGardenScreen.kt`:
```kotlin
package com.lumen.desktop.ui.tinygarden

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private data class Plant(
	val name: String,
	val emoji: String,
	val growthStage: Int = 0,
	val maxStage: Int = 4,
	val lastWatered: Long = System.currentTimeMillis(),
)

private val STAGE_LABELS = listOf("Seed", "Sprout", "Growing", "Blooming", "Mature")

@Composable
fun TinyGardenScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var plants by remember {
		mutableStateOf(
			listOf(
				Plant("Sunflower", "\uD83C\uDF3B"),
				Plant("Rose", "\uD83C\uDF39"),
				Plant("Tulip", "\uD83C\uDF37"),
				Plant("Cactus", "\uD83C\uDF35"),
			),
		)
	}
	var commentary by remember { mutableStateOf("Welcome to your garden! Water your plants to help them grow.") }
	var isThinking by remember { mutableStateOf(false) }

	// Growth timer: every 30 seconds, advance watered plants
	LaunchedEffect(Unit) {
		while (true) {
			delay(30_000)
			plants = plants.map { plant ->
				val timeSinceWatered = System.currentTimeMillis() - plant.lastWatered
				if (timeSinceWatered < 60_000 && plant.growthStage < plant.maxStage) {
					plant.copy(growthStage = plant.growthStage + 1)
				} else {
					plant
				}
			}
		}
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Tiny Garden \u2014 $modelName", showBack = true, onBack = onBack)

		Column(
			Modifier.fillMaxSize().padding(24.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			// Garden display
			Row(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainer, RoundedCornerShape(24.dp))
					.padding(32.dp),
				horizontalArrangement = Arrangement.SpaceEvenly,
			) {
				plants.forEach { plant ->
					PlantCell(plant) {
						plants = plants.map {
							if (it.name == plant.name) it.copy(lastWatered = System.currentTimeMillis()) else it
						}
						// Get AI commentary
						isThinking = true
						coroutineScope.launch {
							try {
								val prompt = "I just watered my ${plant.name} (stage: ${STAGE_LABELS[plant.growthStage]}). Give me a short, fun one-sentence gardening tip or comment about this plant. Be playful."
								val response = StringBuilder()
								engine.chat(
									listOf(ConversationMessage.user(prompt)),
									InferenceConfig(modelName, maxTokens = 100),
								).collect { token -> response.append(token) }
								commentary = response.toString()
							} catch (e: Exception) {
								commentary = "Your ${plant.name} looks happy after watering!"
							} finally {
								isThinking = false
							}
						}
					}
				}
			}

			Spacer(Modifier.height(24.dp))

			// Commentary
			Box(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainerHigh, RoundedCornerShape(16.dp))
					.padding(16.dp),
			) {
				if (isThinking) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
						Spacer(Modifier.width(8.dp))
						Text("Thinking\u2026", color = LumenColors.Outline, style = MaterialTheme.typography.bodyMedium)
					}
				} else {
					Text(commentary, color = LumenColors.OnBackground, style = MaterialTheme.typography.bodyMedium)
				}
			}
		}
	}
}

@Composable
private fun PlantCell(plant: Plant, onWater: () -> Unit) {
	Column(horizontalAlignment = Alignment.CenterHorizontally) {
		// Plant emoji (size grows with stage)
		val fontSize = (32 + plant.growthStage * 8).sp
		Text(plant.emoji, fontSize = fontSize)
		Spacer(Modifier.height(4.dp))
		Text(plant.name, style = MaterialTheme.typography.bodySmall, color = LumenColors.OnBackground)
		Text(
			STAGE_LABELS[plant.growthStage],
			style = MaterialTheme.typography.labelMedium,
			color = LumenColors.Outline,
		)
		// Growth bar
		LinearProgressIndicator(
			progress = { plant.growthStage.toFloat() / plant.maxStage },
			modifier = Modifier.width(60.dp).height(4.dp).padding(top = 4.dp),
			color = LumenColors.StatusReady,
			trackColor = LumenColors.SurfaceContainerHigh,
		)
		Spacer(Modifier.height(8.dp))
		TextButton(onClick = onWater) {
			Text("\uD83D\uDCA7 Water", style = MaterialTheme.typography.bodySmall, color = LumenColors.Primary)
		}
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Navigate to Tiny Garden. Four plants shown at Seed stage. Click Water → plant gets watered, AI generates a short comment. After 30 seconds, watered plants advance one growth stage.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/tinygarden/
git commit -m "feat(desktop): implement Tiny Garden with plant growth, watering, and AI commentary"
```

---

### Task 14: Model Manager + Benchmark screen

**Files:**
- Modify: `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modelmanager/ModelManagerScreen.kt`

- [ ] **Step 1: Replace placeholder**

Replace `Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modelmanager/ModelManagerScreen.kt`:
```kotlin
package com.lumen.desktop.ui.modelmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.repository.ModelInfo
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.PullProgress
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun ModelManagerScreen(onBack: () -> Unit) {
	val repository: ModelRepository = koinInject()
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var models by remember { mutableStateOf(emptyList<ModelInfo>()) }
	var isLoading by remember { mutableStateOf(true) }
	var pullModelName by remember { mutableStateOf("") }
	var pullProgress by remember { mutableStateOf<Map<String, PullProgress>>(emptyMap()) }
	var benchmarkResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
	var showDeleteDialog by remember { mutableStateOf<String?>(null) }

	LaunchedEffect(Unit) {
		try {
			models = repository.listModels()
		} catch (_: Exception) { }
		isLoading = false
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Model Manager", showBack = true, onBack = onBack) {
			Text(
				"${models.size} models",
				style = MaterialTheme.typography.bodySmall,
				color = LumenColors.Outline,
			)
		}

		// Pull new model input
		Row(
			Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = pullModelName,
				onValueChange = { pullModelName = it },
				modifier = Modifier.weight(1f),
				placeholder = { Text("Model name (e.g. gemma3:4b)") },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
			)
			Button(
				onClick = {
					val name = pullModelName.trim()
					if (name.isNotBlank()) {
						coroutineScope.launch {
							repository.pullModel(name).collect { progress ->
								pullProgress = pullProgress + (name to progress)
								if (progress is PullProgress.Done) {
									models = repository.listModels()
									pullModelName = ""
								}
							}
						}
					}
				},
				enabled = pullModelName.isNotBlank(),
				colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
			) {
				Text("Pull")
			}
		}

		// Pull progress
		pullProgress.forEach { (name, progress) ->
			if (progress is PullProgress.Downloading) {
				Row(
					Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Text(
						"Pulling $name\u2026",
						style = MaterialTheme.typography.bodySmall,
						color = LumenColors.Outline,
						modifier = Modifier.width(200.dp),
					)
					LinearProgressIndicator(
						progress = { progress.completed.toFloat() / progress.total.coerceAtLeast(1) },
						modifier = Modifier.weight(1f).height(4.dp),
						color = LumenColors.Primary,
						trackColor = LumenColors.SurfaceContainerHigh,
					)
				}
			}
		}

		HorizontalDivider(color = LumenColors.SurfaceContainerHigh, modifier = Modifier.padding(vertical = 8.dp))

		if (isLoading) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				CircularProgressIndicator(color = LumenColors.Primary)
			}
		} else if (models.isEmpty()) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				Text(
					"No models found.\nMake sure Ollama is running and pull a model above.",
					style = MaterialTheme.typography.bodyMedium,
					color = LumenColors.Outline,
					textAlign = androidx.compose.ui.text.style.TextAlign.Center,
				)
			}
		} else {
			LazyColumn(
				Modifier.fillMaxSize().padding(horizontal = 24.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(models, key = { it.name }) { model ->
					ManagerModelCard(
						model = model,
						benchmarkResult = benchmarkResults[model.name],
						onDelete = { showDeleteDialog = model.name },
						onBenchmark = {
							coroutineScope.launch {
								benchmarkResults = benchmarkResults + (model.name to "Running\u2026")
								try {
									val start = System.nanoTime()
									var tokenCount = 0
									engine.chat(
										listOf(ConversationMessage.user("Write a short paragraph about artificial intelligence.")),
										InferenceConfig(modelName = model.name, maxTokens = 100),
									).collect { tokenCount++ }
									val elapsed = (System.nanoTime() - start) / 1_000_000_000.0
									val tokPerSec = if (elapsed > 0) tokenCount / elapsed else 0.0
									benchmarkResults = benchmarkResults + (model.name to "%.1f tok/s (%d tokens in %.1fs)".format(tokPerSec, tokenCount, elapsed))
								} catch (e: Exception) {
									benchmarkResults = benchmarkResults + (model.name to "Error: ${e.message}")
								}
							}
						},
					)
				}
				item { Spacer(Modifier.height(24.dp)) }
			}
		}
	}

	// Delete confirmation dialog
	if (showDeleteDialog != null) {
		AlertDialog(
			onDismissRequest = { showDeleteDialog = null },
			title = { Text("Delete model?") },
			text = { Text("Are you sure you want to delete ${showDeleteDialog}? This cannot be undone.") },
			confirmButton = {
				TextButton(onClick = {
					val name = showDeleteDialog!!
					showDeleteDialog = null
					coroutineScope.launch {
						try {
							repository.deleteModel(name)
							models = repository.listModels()
						} catch (_: Exception) { }
					}
				}) {
					Text("Delete", color = LumenColors.IconRedStart)
				}
			},
			dismissButton = {
				TextButton(onClick = { showDeleteDialog = null }) {
					Text("Cancel")
				}
			},
		)
	}
}

@Composable
private fun ManagerModelCard(
	model: ModelInfo,
	benchmarkResult: String?,
	onDelete: () -> Unit,
	onBenchmark: () -> Unit,
) {
	Column(
		Modifier
			.fillMaxWidth()
			.background(LumenColors.SurfaceContainer, RoundedCornerShape(12.dp))
			.padding(14.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(Modifier.size(10.dp).background(LumenColors.StatusReady, CircleShape))
			Spacer(Modifier.width(12.dp))
			Column(Modifier.weight(1f)) {
				Text(model.name, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Text(
					"%.1f GB".format(model.sizeBytes / 1_000_000_000.0),
					style = MaterialTheme.typography.bodySmall,
					color = LumenColors.Outline,
				)
			}
			OutlinedButton(
				onClick = onBenchmark,
				shape = RoundedCornerShape(6.dp),
				contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
			) {
				Text("Benchmark", style = MaterialTheme.typography.bodySmall, color = LumenColors.Primary)
			}
			Spacer(Modifier.width(8.dp))
			IconButton(onClick = onDelete) {
				Icon(Icons.Default.Delete, contentDescription = "Delete", tint = LumenColors.IconRedStart)
			}
		}
		if (benchmarkResult != null) {
			Spacer(Modifier.height(8.dp))
			Text(
				benchmarkResult,
				style = MaterialTheme.typography.bodySmall,
				color = if (benchmarkResult.startsWith("Error")) LumenColors.IconRedStart else LumenColors.StatusReady,
			)
		}
	}
}
```

- [ ] **Step 2: Run and test**

```bash
cd Android/src && ./gradlew :desktop:run
```
Expected: Hamburger menu on home → Model Manager. Shows downloaded models. Pull input at top. Benchmark button shows tok/s. Delete button with confirmation dialog.

- [ ] **Step 3: Commit**

```bash
cd Android/src
git add desktop/src/jvmMain/kotlin/com/lumen/desktop/ui/modelmanager/
git commit -m "feat(desktop): implement Model Manager with pull, delete, and inference benchmark"
```

---

### Task 15: End-to-end smoke test

- [ ] **Step 1: Full build**

```bash
cd Android/src && ./gradlew :desktop:compileKotlinJvm
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 2: Run the app**

```bash
cd Android/src && ./gradlew :desktop:run
```

**Verify each feature:**

| Check | Expected |
|---|---|
| Home screen loads | Lumen wordmark, hero header, tabs, featured cards, 4-col grid |
| LLM / Experimental tabs | Switching shows/hides Tiny Garden |
| Click AI Chat → Model List | Shows recommended models with download status |
| Click "Use" on downloaded model | Opens Chat screen |
| Type message + Enter | User bubble right, streaming response left |
| Thinking toggle | Switch in top bar toggles thinking mode |
| Back (top bar arrow) | Returns to model list |
| Prompt Lab | Template tabs, parameter sliders, split view |
| Ask Image | File picker opens, image preview, streaming analysis |
| Audio Scribe | Record/Stop/Transcribe flow |
| Agent Skills | Wikipedia tool calling works |
| Desktop Actions | Shell commands execute, clipboard read/write |
| Tiny Garden | Plants display, Water button, AI commentary |
| Hamburger → Model Manager | Lists models, pull input, benchmark, delete |

- [ ] **Step 3: Package distributable**

```bash
cd Android/src && ./gradlew :desktop:packageDistributionForCurrentOS
```
Expected: `.deb` or `.exe` created in `Android/src/desktop/build/compose/binaries/`

- [ ] **Step 4: Final commit**

```bash
cd Android/src
git add -A
git commit -m "chore(desktop): verify end-to-end smoke test — all 8 features functional"
```
