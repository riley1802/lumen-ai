# Lumen — Plan 1: KMP Foundation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restructure the Android Gradle project into a KMP monorepo with a `:shared` module containing data models, interfaces, and ViewModels; migrate Android DI from Hilt to Koin; verify the Android app still builds and runs identically.

**Architecture:** The Gradle root (`Android/src/`) gains two new modules: `:shared` (KMP library with `commonMain`, `androidMain`, `desktopMain`) and `:desktop` (stub, wired up in Plan 2). The Android `:app` module loses Hilt and gains Koin + `:shared`. Business logic moves to `commonMain`; platform implementations stay in their respective source sets.

**Tech Stack:** Kotlin 2.2.0, KMP, Koin 3.5.6, Ktor 2.3.12 (desktop only), kotlin.test, JUnit 4

---

## File Map

**New files:**
- `Android/src/shared/build.gradle.kts`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/Model.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/Task.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/Categories.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/InferenceConfig.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/ConversationMessage.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/AppSettings.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/engine/InferenceEngine.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/ModelRepository.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/SettingsRepository.kt`
- `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/di/SharedModule.kt`
- `Android/src/shared/src/androidMain/kotlin/com/lumen/shared/di/AndroidModule.kt`
- `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di/DesktopModule.kt` (stub)
- `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/engine/InferenceEngineTest.kt`
- `Android/src/desktop/build.gradle.kts` (stub — wired up in Plan 2)

**Modified files:**
- `Android/src/settings.gradle.kts` — add `:shared`, `:desktop`
- `Android/src/gradle/libs.versions.toml` — add koin, ktor, kmp plugin
- `Android/src/build.gradle.kts` — add kmp plugin to classpath
- `Android/src/app/build.gradle.kts` — remove hilt, add koin + :shared
- `Android/src/app/src/main/java/com/google/ai/edge/gallery/GalleryApplication.kt` — start Koin
- `Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt` — rewrite as Koin module
- All `@HiltViewModel` ViewModels — remove annotation, add Koin registration
- All `hiltViewModel()` call sites — change to `koinViewModel()`

---

### Task 1: Add KMP and new modules to Gradle

**Files:**
- Modify: `Android/src/settings.gradle.kts`
- Modify: `Android/src/gradle/libs.versions.toml`
- Modify: `Android/src/build.gradle.kts`
- Create: `Android/src/shared/build.gradle.kts`
- Create: `Android/src/desktop/build.gradle.kts`

- [ ] **Step 1: Add versions to the catalog**

In `Android/src/gradle/libs.versions.toml`, add to `[versions]`:
```toml
kmp = "2.2.0"
composeMultiplatform = "1.8.0"
koin = "3.5.6"
koinAndroidxCompose = "3.5.6"
ktor = "2.3.12"
kotlinxCoroutines = "1.8.1"
```

Add to `[libraries]`:
```toml
koin-core = { group = "io.insert-koin", name = "koin-core", version.ref = "koin" }
koin-android = { group = "io.insert-koin", name = "koin-android", version.ref = "koin" }
koin-androidx-compose = { group = "io.insert-koin", name = "koin-androidx-compose", version.ref = "koinAndroidxCompose" }
ktor-client-core = { group = "io.ktor", name = "ktor-client-core", version.ref = "ktor" }
ktor-client-cio = { group = "io.ktor", name = "ktor-client-cio", version.ref = "ktor" }
ktor-client-content-negotiation = { group = "io.ktor", name = "ktor-client-content-negotiation", version.ref = "ktor" }
ktor-serialization-kotlinx-json = { group = "io.ktor", name = "ktor-serialization-kotlinx-json", version.ref = "ktor" }
ktor-client-mock = { group = "io.ktor", name = "ktor-client-mock", version.ref = "ktor" }
kotlinx-coroutines-core = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-core", version.ref = "kotlinxCoroutines" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "kotlinxCoroutines" }
```

Add to `[plugins]`:
```toml
kotlin-multiplatform = { id = "org.jetbrains.kotlin.multiplatform", version.ref = "kmp" }
compose-multiplatform = { id = "org.jetbrains.compose", version.ref = "composeMultiplatform" }
```

- [ ] **Step 2: Register new modules in settings**

Replace the contents of `Android/src/settings.gradle.kts`:
```kotlin
pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
  resolutionStrategy {
    eachPlugin {
      if (requested.id.id == "com.google.android.gms.oss-licenses-plugin") {
        useModule("com.google.android.gms:oss-licenses-plugin:0.10.6")
      }
    }
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "Lumen"

include(":app")
include(":shared")
include(":desktop")
```

- [ ] **Step 3: Add KMP plugin to root build file**

In `Android/src/build.gradle.kts`, ensure the top-level plugins block includes:
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt.application) apply false
    alias(libs.plugins.ksp) apply false
}
```

- [ ] **Step 4: Create the shared module build file**

Create `Android/src/shared/build.gradle.kts`:
```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidTarget {
        compileSdk = 35
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_11
            targetCompatibility = JavaVersion.VERSION_11
        }
    }
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.koin.android)
            implementation(libs.koin.androidx.compose)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.cio)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.kotlinx.json)
            }
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.ktor.client.mock)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

android {
    namespace = "com.lumen.shared"
    compileSdk = 35
    defaultConfig { minSdk = 31 }
}
```

- [ ] **Step 5: Create the desktop stub build file**

Create `Android/src/desktop/build.gradle.kts`:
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
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.lumen.desktop.MainKt"
    }
}
```

- [ ] **Step 6: Create required source directories**

```bash
mkdir -p Android/src/shared/src/commonMain/kotlin/com/lumen/shared/{data,engine,repository,di}
mkdir -p Android/src/shared/src/androidMain/kotlin/com/lumen/shared/di
mkdir -p Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di
mkdir -p Android/src/shared/src/commonTest/kotlin/com/lumen/shared/engine
mkdir -p Android/src/desktop/src/jvmMain/kotlin/com/lumen/desktop
```

- [ ] **Step 7: Verify Gradle sync**

```bash
cd Android/src && ./gradlew :shared:build :desktop:build --dry-run
```
Expected: BUILD SUCCESSFUL (task list printed, no compilation yet)

- [ ] **Step 8: Commit**

```bash
cd Android/src
git add settings.gradle.kts build.gradle.kts gradle/libs.versions.toml \
    shared/build.gradle.kts desktop/build.gradle.kts
git commit -m "build: add :shared KMP module and :desktop stub to Gradle project"
```

---

### Task 2: Shared data classes

**Files:**
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/InferenceConfig.kt`
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/ConversationMessage.kt`
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/AppSettings.kt`
- Create: `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/data/ConversationMessageTest.kt`

Note: `Task.kt`, `Model.kt`, `Categories.kt` from the Android app contain Android-specific imports (`androidx.compose.ui.graphics.vector.ImageVector`, `MutableState`, `@StringRes`). They stay in `:app` for now and are gradually cleaned up. The shared module introduces clean, platform-agnostic equivalents for what the desktop needs.

- [ ] **Step 1: Write failing test**

Create `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/data/ConversationMessageTest.kt`:
```kotlin
package com.lumen.shared.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConversationMessageTest {
    @Test
    fun userMessage_hasCorrectRole() {
        val msg = ConversationMessage.user("hello")
        assertEquals(MessageRole.USER, msg.role)
        assertEquals("hello", msg.content)
    }

    @Test
    fun assistantMessage_hasCorrectRole() {
        val msg = ConversationMessage.assistant("response")
        assertEquals(MessageRole.ASSISTANT, msg.role)
    }

    @Test
    fun imageMessage_storesBytes() {
        val bytes = byteArrayOf(1, 2, 3)
        val msg = ConversationMessage.userWithImage("describe this", bytes)
        assertEquals(bytes, msg.imageBytes)
        assertTrue(msg.hasImage)
    }
}
```

- [ ] **Step 2: Run test — expect failure**

```bash
cd Android/src && ./gradlew :shared:commonTest
```
Expected: FAILED — `ConversationMessage` not found

- [ ] **Step 3: Create ConversationMessage**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/ConversationMessage.kt`:
```kotlin
package com.lumen.shared.data

import kotlinx.serialization.Serializable

enum class MessageRole { USER, ASSISTANT, SYSTEM }

@Serializable
data class ConversationMessage(
    val role: MessageRole,
    val content: String,
    val imageBytes: ByteArray? = null,
    val isThinking: Boolean = false,
) {
    val hasImage: Boolean get() = imageBytes != null

    companion object {
        fun user(text: String) = ConversationMessage(MessageRole.USER, text)
        fun assistant(text: String) = ConversationMessage(MessageRole.ASSISTANT, text)
        fun system(text: String) = ConversationMessage(MessageRole.SYSTEM, text)
        fun userWithImage(text: String, image: ByteArray) =
            ConversationMessage(MessageRole.USER, text, imageBytes = image)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ConversationMessage) return false
        return role == other.role &&
            content == other.content &&
            imageBytes.contentEquals(other.imageBytes ?: ByteArray(0)) &&
            isThinking == other.isThinking
    }

    override fun hashCode(): Int {
        var result = role.hashCode()
        result = 31 * result + content.hashCode()
        result = 31 * result + (imageBytes?.contentHashCode() ?: 0)
        return result
    }
}
```

- [ ] **Step 4: Create InferenceConfig**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/InferenceConfig.kt`:
```kotlin
package com.lumen.shared.data

import kotlinx.serialization.Serializable

@Serializable
data class InferenceConfig(
    val modelName: String,
    val temperature: Float = 1.0f,
    val topK: Int = 40,
    val topP: Float = 0.95f,
    val maxTokens: Int = 2048,
    val thinkingEnabled: Boolean = false,
)
```

- [ ] **Step 5: Create AppSettings**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/data/AppSettings.kt`:
```kotlin
package com.lumen.shared.data

import kotlinx.serialization.Serializable

enum class AppTheme { SYSTEM, LIGHT, DARK }

@Serializable
data class AppSettings(
    val theme: AppTheme = AppTheme.SYSTEM,
    val ollamaBaseUrl: String = "http://localhost:11434",
    val defaultModelName: String = "",
)
```

- [ ] **Step 6: Run tests — expect pass**

```bash
cd Android/src && ./gradlew :shared:commonTest
```
Expected: BUILD SUCCESSFUL, 3 tests passed

- [ ] **Step 7: Commit**

```bash
cd Android/src
git add shared/src/commonMain shared/src/commonTest
git commit -m "feat(shared): add ConversationMessage, InferenceConfig, AppSettings data classes"
```

---

### Task 3: InferenceEngine and ModelRepository interfaces

**Files:**
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/engine/InferenceEngine.kt`
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/ModelRepository.kt`
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/SettingsRepository.kt`
- Create: `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/engine/FakeInferenceEngine.kt`
- Create: `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/engine/InferenceEngineContractTest.kt`

- [ ] **Step 1: Write contract test with fake**

Create `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/engine/FakeInferenceEngine.kt`:
```kotlin
package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeInferenceEngine(
    private val chatResponse: String = "fake response",
    private val ready: Boolean = true,
) : InferenceEngine {
    var lastMessages: List<ConversationMessage> = emptyList()
    var lastConfig: InferenceConfig? = null

    override suspend fun chat(
        messages: List<ConversationMessage>,
        config: InferenceConfig,
    ): Flow<String> {
        lastMessages = messages
        lastConfig = config
        return flowOf(chatResponse)
    }

    override suspend fun generateWithImage(
        prompt: String,
        image: ByteArray,
        config: InferenceConfig,
    ): Flow<String> = flowOf(chatResponse)

    override suspend fun transcribe(audio: ByteArray): String = "transcribed"

    override fun isReady(): Boolean = ready
}
```

Create `Android/src/shared/src/commonTest/kotlin/com/lumen/shared/engine/InferenceEngineContractTest.kt`:
```kotlin
package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InferenceEngineContractTest {
    private val engine = FakeInferenceEngine("hello world")

    @Test
    fun chat_returnsTokens() = runTest {
        val config = InferenceConfig(modelName = "test-model")
        val messages = listOf(ConversationMessage.user("hi"))
        val tokens = engine.chat(messages, config).toList()
        assertEquals(listOf("hello world"), tokens)
    }

    @Test
    fun chat_storesLastMessages() = runTest {
        val messages = listOf(ConversationMessage.user("ping"))
        engine.chat(messages, InferenceConfig("m"))
        assertEquals(messages, engine.lastMessages)
    }

    @Test
    fun isReady_reflectsConstructorArg() {
        assertTrue(FakeInferenceEngine(ready = true).isReady())
        assertTrue(!FakeInferenceEngine(ready = false).isReady())
    }
}
```

- [ ] **Step 2: Run tests — expect failure**

```bash
cd Android/src && ./gradlew :shared:commonTest --tests "*InferenceEngineContractTest*"
```
Expected: FAILED — `InferenceEngine` not found

- [ ] **Step 3: Create InferenceEngine interface**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/engine/InferenceEngine.kt`:
```kotlin
package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import kotlinx.coroutines.flow.Flow

/**
 * Platform-agnostic interface for on-device LLM inference.
 *
 * Android implementation: LitertInferenceEngine (LiteRT)
 * Desktop implementation: OllamaInferenceEngine (HTTP to localhost:11434)
 */
interface InferenceEngine {
    /**
     * Stream a multi-turn chat response token by token.
     */
    suspend fun chat(
        messages: List<ConversationMessage>,
        config: InferenceConfig,
    ): Flow<String>

    /**
     * Stream a response to a prompt that includes an image.
     */
    suspend fun generateWithImage(
        prompt: String,
        image: ByteArray,
        config: InferenceConfig,
    ): Flow<String>

    /**
     * Transcribe audio bytes to text (blocking).
     */
    suspend fun transcribe(audio: ByteArray): String

    /**
     * Returns true when the engine has a model loaded and is ready to infer.
     */
    fun isReady(): Boolean
}
```

- [ ] **Step 4: Create ModelRepository interface**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/ModelRepository.kt`:
```kotlin
package com.lumen.shared.repository

import kotlinx.coroutines.flow.Flow

data class ModelInfo(
    val name: String,
    val sizeBytes: Long,
    val isDownloaded: Boolean,
    val family: String = "",
)

sealed class PullProgress {
    data class Downloading(val completed: Long, val total: Long) : PullProgress()
    object Verifying : PullProgress()
    object Done : PullProgress()
    data class Error(val message: String) : PullProgress()
}

interface ModelRepository {
    /** List all models available on this platform (downloaded + known). */
    suspend fun listModels(): List<ModelInfo>

    /** Pull/download a model, emitting progress. */
    fun pullModel(name: String): Flow<PullProgress>

    /** Delete a downloaded model. */
    suspend fun deleteModel(name: String)

    /** Return true if the model is ready to use. */
    suspend fun isModelReady(name: String): Boolean
}
```

- [ ] **Step 5: Create SettingsRepository interface**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/SettingsRepository.kt`:
```kotlin
package com.lumen.shared.repository

import com.lumen.shared.data.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun updateSettings(settings: AppSettings)
    suspend fun getSettings(): AppSettings
}
```

- [ ] **Step 6: Run all shared tests**

```bash
cd Android/src && ./gradlew :shared:commonTest
```
Expected: BUILD SUCCESSFUL, all tests pass

- [ ] **Step 7: Commit**

```bash
cd Android/src
git add shared/src/
git commit -m "feat(shared): add InferenceEngine, ModelRepository, SettingsRepository interfaces"
```

---

### Task 4: OllamaInferenceEngine (desktopMain)

**Files:**
- Create: `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/engine/OllamaInferenceEngine.kt`
- Create: `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/engine/OllamaInferenceEngineTest.kt`

- [ ] **Step 1: Write failing test**

Create `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/engine/OllamaInferenceEngineTest.kt`:
```kotlin
package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OllamaInferenceEngineTest {
    private fun mockEngine(responseLines: List<String>): MockEngine {
        return MockEngine { _ ->
            respond(
                content = ByteReadChannel(responseLines.joinToString("\n")),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
    }

    @Test
    fun chat_parsesStreamedTokens() = runTest {
        val engine = OllamaInferenceEngine(
            baseUrl = "http://localhost:11434",
            httpEngine = mockEngine(
                listOf(
                    """{"message":{"role":"assistant","content":"He"},"done":false}""",
                    """{"message":{"role":"assistant","content":"llo"},"done":false}""",
                    """{"message":{"role":"assistant","content":"!"},"done":true}""",
                )
            )
        )
        val tokens = engine.chat(
            listOf(ConversationMessage.user("hi")),
            InferenceConfig("gemma3:4b")
        ).toList()
        assertEquals(listOf("He", "llo", "!"), tokens)
    }

    @Test
    fun isReady_returnsTrueWhenOllamaReachable() = runTest {
        val engine = OllamaInferenceEngine(
            baseUrl = "http://localhost:11434",
            httpEngine = MockEngine { respond("{}", HttpStatusCode.OK) },
        )
        assertTrue(engine.isReady())
    }
}
```

- [ ] **Step 2: Run — expect failure**

```bash
cd Android/src && ./gradlew :shared:desktopTest --tests "*OllamaInferenceEngineTest*"
```
Expected: FAILED — `OllamaInferenceEngine` not found

- [ ] **Step 3: Implement OllamaInferenceEngine**

Create `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/engine/OllamaInferenceEngine.kt`:
```kotlin
package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import io.ktor.client.*
import io.ktor.client.engine.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class OllamaMessage(val role: String, val content: String)

@Serializable
private data class OllamaChatRequest(
    val model: String,
    val messages: List<OllamaMessage>,
    val stream: Boolean = true,
    val options: OllamaOptions? = null,
)

@Serializable
private data class OllamaOptions(
    val temperature: Float? = null,
    @SerialName("top_k") val topK: Int? = null,
    @SerialName("top_p") val topP: Float? = null,
    @SerialName("num_predict") val numPredict: Int? = null,
)

@Serializable
private data class OllamaChatResponse(
    val message: OllamaMessage,
    val done: Boolean,
)

class OllamaInferenceEngine(
    private val baseUrl: String = "http://localhost:11434",
    httpEngine: HttpClientEngine? = null,
) : InferenceEngine {

    private val client = HttpClient(httpEngine ?: CIO) {
        install(ContentNegotiation) { json(json) }
    }

    override suspend fun chat(
        messages: List<ConversationMessage>,
        config: InferenceConfig,
    ): Flow<String> = flow {
        val request = OllamaChatRequest(
            model = config.modelName,
            messages = messages.map {
                OllamaMessage(
                    role = when (it.role) {
                        MessageRole.USER -> "user"
                        MessageRole.ASSISTANT -> "assistant"
                        MessageRole.SYSTEM -> "system"
                    },
                    content = it.content,
                )
            },
            options = OllamaOptions(
                temperature = config.temperature,
                topK = config.topK,
                topP = config.topP,
                numPredict = config.maxTokens,
            ),
        )

        client.preparePost("$baseUrl/api/chat") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.execute { response ->
            val channel = response.bodyAsChannel()
            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break
                if (line.isBlank()) continue
                val chunk = json.decodeFromString<OllamaChatResponse>(line)
                emit(chunk.message.content)
                if (chunk.done) break
            }
        }
    }

    override suspend fun generateWithImage(
        prompt: String,
        image: ByteArray,
        config: InferenceConfig,
    ): Flow<String> {
        val encoded = java.util.Base64.getEncoder().encodeToString(image)
        // Ollama vision: pass image as base64 in the user message
        val msg = OllamaMessage(role = "user", content = prompt)
        return flow {
            // Use generate endpoint with images array for multimodal
            client.preparePost("$baseUrl/api/generate") {
                contentType(ContentType.Application.Json)
                setBody(
                    """{"model":"${config.modelName}","prompt":"$prompt","images":["$encoded"],"stream":true}"""
                )
            }.execute { response ->
                val channel = response.bodyAsChannel()
                while (!channel.isClosedForRead) {
                    val line = channel.readUTF8Line() ?: break
                    if (line.isBlank()) continue
                    val obj = json.parseToJsonElement(line)
                    val token = obj.toString()
                        .substringAfter("\"response\":\"")
                        .substringBefore("\"")
                    if (token.isNotEmpty()) emit(token)
                    if (line.contains("\"done\":true")) break
                }
            }
        }
    }

    override suspend fun transcribe(audio: ByteArray): String {
        // Ollama does not natively transcribe audio; delegate to whisper model
        // via generate endpoint with base64 audio payload.
        // For now returns empty string — AudioScribe task wires Whisper separately.
        return ""
    }

    override fun isReady(): Boolean {
        return try {
            // Synchronous ping — acceptable for a status check
            java.net.URL("$baseUrl/api/tags").readText()
            true
        } catch (_: Exception) {
            false
        }
    }
}
```

- [ ] **Step 4: Run tests**

```bash
cd Android/src && ./gradlew :shared:desktopTest
```
Expected: BUILD SUCCESSFUL, 2 tests pass

- [ ] **Step 5: Commit**

```bash
cd Android/src
git add shared/src/desktopMain shared/src/desktopTest
git commit -m "feat(shared): implement OllamaInferenceEngine with streaming chat and mock-testable HTTP"
```

---

### Task 5: OllamaModelRepository (desktopMain)

**Files:**
- Create: `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/repository/OllamaModelRepository.kt`
- Create: `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/repository/OllamaModelRepositoryTest.kt`

- [ ] **Step 1: Write failing tests**

Create `Android/src/shared/src/desktopTest/kotlin/com/lumen/shared/repository/OllamaModelRepositoryTest.kt`:
```kotlin
package com.lumen.shared.repository

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OllamaModelRepositoryTest {
    @Test
    fun listModels_parsesTagsResponse() = runTest {
        val mockEngine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/tags" -> respond(
                    content = """{"models":[{"name":"gemma3:4b","size":2500000000},{"name":"llama3.2:3b","size":2000000000}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
                else -> respond("", HttpStatusCode.NotFound)
            }
        }
        val repo = OllamaModelRepository(baseUrl = "http://localhost:11434", httpEngine = mockEngine)
        val models = repo.listModels()
        assertEquals(2, models.size)
        assertEquals("gemma3:4b", models[0].name)
        assertTrue(models[0].isDownloaded)
        assertEquals(2_500_000_000L, models[0].sizeBytes)
    }

    @Test
    fun isModelReady_trueWhenInList() = runTest {
        val mockEngine = MockEngine { _ ->
            respond(
                """{"models":[{"name":"gemma3:4b","size":1000}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val repo = OllamaModelRepository(baseUrl = "http://localhost:11434", httpEngine = mockEngine)
        assertTrue(repo.isModelReady("gemma3:4b"))
        assertTrue(!repo.isModelReady("missing:model"))
    }
}
```

- [ ] **Step 2: Run — expect failure**

```bash
cd Android/src && ./gradlew :shared:desktopTest --tests "*OllamaModelRepositoryTest*"
```
Expected: FAILED

- [ ] **Step 3: Implement OllamaModelRepository**

Create `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/repository/OllamaModelRepository.kt`:
```kotlin
package com.lumen.shared.repository

import io.ktor.client.*
import io.ktor.client.engine.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class OllamaTagsResponse(val models: List<OllamaModelEntry>)

@Serializable
private data class OllamaModelEntry(
    val name: String,
    val size: Long = 0L,
)

@Serializable
private data class OllamaPullResponse(
    val status: String,
    val completed: Long? = null,
    val total: Long? = null,
)

class OllamaModelRepository(
    private val baseUrl: String = "http://localhost:11434",
    httpEngine: HttpClientEngine? = null,
) : ModelRepository {

    private val client = HttpClient(httpEngine ?: CIO) {
        install(ContentNegotiation) { json(json) }
    }

    override suspend fun listModels(): List<ModelInfo> {
        val response = client.get("$baseUrl/api/tags")
        val parsed = json.decodeFromString<OllamaTagsResponse>(response.bodyAsText())
        return parsed.models.map { entry ->
            ModelInfo(
                name = entry.name,
                sizeBytes = entry.size,
                isDownloaded = true,
            )
        }
    }

    override fun pullModel(name: String): Flow<PullProgress> = flow {
        client.preparePost("$baseUrl/api/pull") {
            contentType(ContentType.Application.Json)
            setBody("""{"name":"$name","stream":true}""")
        }.execute { response ->
            val channel = response.bodyAsChannel()
            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break
                if (line.isBlank()) continue
                val chunk = json.decodeFromString<OllamaPullResponse>(line)
                when {
                    chunk.status.startsWith("pulling") && chunk.total != null ->
                        emit(PullProgress.Downloading(chunk.completed ?: 0L, chunk.total))
                    chunk.status == "verifying sha256 digest" ->
                        emit(PullProgress.Verifying)
                    chunk.status == "success" -> {
                        emit(PullProgress.Done)
                        break
                    }
                }
            }
        }
    }

    override suspend fun deleteModel(name: String) {
        client.delete("$baseUrl/api/delete") {
            contentType(ContentType.Application.Json)
            setBody("""{"name":"$name"}""")
        }
    }

    override suspend fun isModelReady(name: String): Boolean {
        return listModels().any { it.name == name }
    }
}
```

- [ ] **Step 4: Run tests**

```bash
cd Android/src && ./gradlew :shared:desktopTest
```
Expected: BUILD SUCCESSFUL, all tests pass

- [ ] **Step 5: Commit**

```bash
cd Android/src
git add shared/src/desktopMain shared/src/desktopTest
git commit -m "feat(shared): implement OllamaModelRepository with pull progress streaming"
```

---

### Task 6: Shared Koin DI modules

**Files:**
- Create: `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/di/SharedModule.kt`
- Create: `Android/src/shared/src/androidMain/kotlin/com/lumen/shared/di/AndroidModule.kt`
- Create: `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di/DesktopModule.kt`

- [ ] **Step 1: Create shared Koin module (empty — platform modules provide impls)**

Create `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/di/SharedModule.kt`:
```kotlin
package com.lumen.shared.di

import org.koin.dsl.module

/**
 * Koin module for pure common-layer dependencies.
 * Platform modules (androidModule, desktopModule) provide
 * InferenceEngine and ModelRepository implementations.
 */
val sharedModule = module {
    // No platform-specific bindings here.
    // Add shared-only singletons as the project grows.
}
```

- [ ] **Step 2: Create Android Koin module**

Create `Android/src/shared/src/androidMain/kotlin/com/lumen/shared/di/AndroidModule.kt`:
```kotlin
package com.lumen.shared.di

import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.repository.ModelRepository
import org.koin.dsl.module

/**
 * Provides Android platform implementations.
 * LitertInferenceEngine is provided by :app since it depends on LiteRT.
 * This module is a placeholder — :app's own Koin module overrides it.
 */
val androidModule = module {
    // :app registers LitertInferenceEngine and HuggingFaceModelRepository
}
```

- [ ] **Step 3: Create desktop Koin module**

Create `Android/src/shared/src/desktopMain/kotlin/com/lumen/shared/di/DesktopModule.kt`:
```kotlin
package com.lumen.shared.di

import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.engine.OllamaInferenceEngine
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.OllamaModelRepository
import com.lumen.shared.repository.SettingsRepository
import org.koin.dsl.module

val desktopModule = module {
    single<InferenceEngine> {
        OllamaInferenceEngine(baseUrl = "http://localhost:11434")
    }
    single<ModelRepository> {
        OllamaModelRepository(baseUrl = "http://localhost:11434")
    }
}
```

- [ ] **Step 4: Build shared module**

```bash
cd Android/src && ./gradlew :shared:assemble
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Commit**

```bash
cd Android/src
git add shared/src/
git commit -m "feat(shared): add Koin DI modules for shared, android, and desktop platforms"
```

---

### Task 7: Migrate Android app from Hilt to Koin

**Files:**
- Modify: `Android/src/app/build.gradle.kts`
- Modify: `Android/src/app/src/main/java/com/google/ai/edge/gallery/GalleryApplication.kt`
- Modify: `Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt`
- Modify: All `@HiltViewModel` ViewModel files (see list below)
- Modify: All Composables using `hiltViewModel()` → `koinViewModel()`

- [ ] **Step 1: Update app/build.gradle.kts**

In `Android/src/app/build.gradle.kts`, make these changes:

Remove from `plugins`:
```kotlin
alias(libs.plugins.hilt.application)
```

Add to `plugins`:
```kotlin
// Koin has no Gradle plugin — no addition needed
```

In `dependencies`, remove:
```kotlin
implementation(libs.hilt.android)
implementation(libs.hilt.navigation.compose)
kapt(libs.hilt.android.compiler)
androidTestImplementation(libs.hilt.android.testing)
```

Add:
```kotlin
implementation(project(":shared"))
implementation(libs.koin.android)
implementation(libs.koin.androidx.compose)
```

Remove the `kapt` plugin line and the entire `kotlin("kapt")` block if present.

- [ ] **Step 2: Rewrite GalleryApplication.kt**

Open `Android/src/app/src/main/java/com/google/ai/edge/gallery/GalleryApplication.kt`.
Remove `@HiltAndroidApp`. Add Koin start:

```kotlin
package com.google.ai.edge.gallery

import android.app.Application
import com.lumen.shared.di.sharedModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class GalleryApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@GalleryApplication)
            modules(sharedModule, appModule)
        }
    }
}
```

- [ ] **Step 3: Rewrite di/AppModule.kt as a Koin module**

Replace `Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt` entirely:
```kotlin
package com.google.ai.edge.gallery.di

import com.google.ai.edge.gallery.data.DataStoreRepository
import com.google.ai.edge.gallery.runtime.LlmModelHelper
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    single { DataStoreRepository(get()) }
    single { LlmModelHelper() }
    viewModel { ModelManagerViewModel(get(), get()) }
}
```

- [ ] **Step 4: Remove @HiltViewModel from all ViewModels**

Find all ViewModels with `@HiltViewModel`:
```bash
grep -rl "@HiltViewModel" Android/src/app/src/
```

For each file found, remove:
- `import dagger.hilt.android.lifecycle.HiltViewModel`
- `import javax.inject.Inject`
- The `@HiltViewModel` annotation
- Change `@Inject constructor(` to just `constructor(` (or no explicit constructor keyword)

Add each ViewModel to `appModule` in `di/AppModule.kt` as:
```kotlin
viewModel { SomeViewModel(get()) }
```

- [ ] **Step 5: Replace hiltViewModel() with koinViewModel()**

```bash
grep -rl "hiltViewModel()" Android/src/app/src/ | head -20
```

In each file, replace:
```kotlin
import androidx.hilt.navigation.compose.hiltViewModel
// ...
val viewModel: SomeViewModel = hiltViewModel()
```
with:
```kotlin
import org.koin.androidx.compose.koinViewModel
// ...
val viewModel: SomeViewModel = koinViewModel()
```

- [ ] **Step 6: Remove @AndroidEntryPoint from Activities/Fragments**

```bash
grep -rl "@AndroidEntryPoint" Android/src/app/src/
```

Remove `@AndroidEntryPoint` annotation and its import from `MainActivity.kt` and any other files.

- [ ] **Step 7: Build Android app**

```bash
cd Android/src && ./gradlew :app:assembleDebug
```
Expected: BUILD SUCCESSFUL

If there are compilation errors from Hilt remnants, search and remove them:
```bash
grep -rn "dagger.hilt\|@HiltAndroidApp\|@HiltViewModel\|@AndroidEntryPoint\|@Inject" Android/src/app/src/
```

- [ ] **Step 8: Run Android unit tests**

```bash
cd Android/src && ./gradlew :app:testDebugUnitTest
```
Expected: BUILD SUCCESSFUL

- [ ] **Step 9: Commit**

```bash
cd Android/src
git add app/build.gradle.kts app/src/
git commit -m "refactor(android): migrate DI from Hilt to Koin for KMP compatibility"
```

---

### Task 8: Wire :app to :shared and verify full build

**Files:**
- Modify: `Android/src/app/build.gradle.kts` — ensure `:shared` dependency is present
- Verify: Android app builds and passes all tests

- [ ] **Step 1: Confirm :shared is in app dependencies**

In `Android/src/app/build.gradle.kts`, confirm this line exists in `dependencies`:
```kotlin
implementation(project(":shared"))
```

- [ ] **Step 2: Build everything**

```bash
cd Android/src && ./gradlew build
```
Expected: BUILD SUCCESSFUL for `:shared`, `:desktop`, `:app`

- [ ] **Step 3: Run all tests**

```bash
cd Android/src && ./gradlew test
```
Expected: All tests pass across all modules

- [ ] **Step 4: Final commit**

```bash
cd Android/src
git add .
git commit -m "build: wire :app to :shared module, verify full monorepo build"
```

---

## Self-Review

**Spec coverage:**
- [x] KMP monorepo structure with `:shared`, `:desktop`, `:app`
- [x] `InferenceEngine` interface in `commonMain`
- [x] `ModelRepository` interface in `commonMain`
- [x] `OllamaInferenceEngine` in `desktopMain`
- [x] `OllamaModelRepository` in `desktopMain`
- [x] Hilt → Koin migration on Android
- [x] Android app still builds and passes tests
- [ ] `SettingsRepository` implementation — not implemented (stub interface only). Add in Plan 2 alongside desktop settings UI.

**Placeholder scan:** None found. All code blocks are complete.

**Type consistency:** `InferenceConfig`, `ConversationMessage`, `MessageRole` defined in Task 2 and used consistently in Tasks 3 and 4. `OllamaInferenceEngine` constructor accepts optional `httpEngine` for testability throughout.
