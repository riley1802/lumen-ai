# Phone Data Mining — Phase 1 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stand up a complete end-to-end pipeline that collects SMS messages on a Galaxy Z Fold 7, buffers them locally, syncs them to the existing `lumen-server` desktop backend over Tailscale, embeds memory-worthy events, and surfaces them in a "Phone Data" card in the Lumen Android app's drawer.

**Architecture:** Phone is a dumb-but-resilient collector — collect → buffer in Room → sync via network-aware engine (foreground service on Wi-Fi, WorkManager on cellular) → POST to `lumen-server`. Desktop is the brain — Postgres+pgvector store, async memory enricher reusing existing `EmbeddingService` + `MemoryExtractionService`. SMS is the only collector in Phase 1; the rest are added in Phase 2 by cloning the SmsCollector pattern.

**Tech Stack:**
- Phone: Kotlin 2.2.0, Compose (BOM 2026.02.00), Koin DI, Room (new), WorkManager, DataStore (Protobuf, existing), Ktor client (new on app side)
- Server: Kotlin/JVM, Ktor 2.3.12, Exposed 0.44.1, Hikari, Postgres 16 + pgvector, Koin
- Tests: JUnit4 + kotlinx-coroutines-test on phone, kotlin-test + ktor-server-test-host + Testcontainers on server

**Spec:** See `/home/rileyt/.claude/plans/generic-fluttering-brook.md` (the plan-mode design doc that this implementation plan executes).

---

## File structure

### New files (server)

```
Android/src/server/src/main/kotlin/com/lumen/server/phonedata/
├── PhoneEvents.kt              # Exposed table + ALTER TABLE for JSONB column
├── PhoneEventDto.kt            # Wire-format @Serializable data classes
├── PhoneEventRepository.kt     # Interface + Postgres impl
├── PhoneRoutes.kt              # POST/GET /api/phone/events, GET /api/phone/status
└── PhoneMemoryEnricher.kt      # Background coroutine, reuses existing services

Android/src/server/src/test/kotlin/com/lumen/server/phonedata/
├── PhoneEventRepositoryTest.kt # Testcontainers Postgres+pgvector
├── PhoneRoutesTest.kt          # Ktor testApplication, fake repository
└── PhoneMemoryEnricherTest.kt  # Fake repo + fake services
```

### New files (phone)

```
Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/
├── Collector.kt                          # Interface + RawEvent data class
├── PhoneDataModule.kt                    # Koin module fragment for this feature
├── collectors/SmsCollector.kt            # Phase 1's only collector
├── outbox/OutboxDatabase.kt              # Room database
├── outbox/PendingEventEntity.kt          # Room entity
├── outbox/PendingEventDao.kt             # Room DAO
├── sync/SyncEngine.kt                    # Orchestrator
├── sync/NetworkModeController.kt         # Wi-Fi vs cellular switcher
├── sync/PhoneDataForegroundService.kt    # Wi-Fi real-time path
├── sync/PhoneDataPeriodicWorker.kt       # Cellular path
├── sync/BackfillWorker.kt                # One-time historical pull per source
├── sync/PhoneDataSyncClient.kt           # Ktor client wrapper
├── discovery/TailscaleDiscovery.kt       # MagicDNS + peer scan
├── pairing/PairingStore.kt               # DataStore wrapper for token + host
├── ui/PhoneDataRoute.kt                  # Nav graph entry
├── ui/PhoneDataScreen.kt                 # Compose UI
└── ui/PhoneDataViewModel.kt              # State holder

Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/
├── outbox/PendingEventDaoTest.kt
├── collectors/SmsCollectorTest.kt
├── sync/PhoneDataSyncClientTest.kt
├── sync/SyncEngineTest.kt
└── discovery/TailscaleDiscoveryTest.kt
```

### Modified files

```
Android/src/gradle/libs.versions.toml                                     # Add Room + test deps
Android/src/server/build.gradle.kts                                       # Add test deps + Testcontainers
Android/src/app/build.gradle.kts                                          # Add Room (KSP), Ktor client, Robolectric
Android/src/app/src/main/AndroidManifest.xml                              # Permissions + service registration
Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt  # Wire phonedata Koin bindings
Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt           # New SquareDrawerItem
Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/navigation/GalleryNavGraph.kt# New route
Android/src/app/src/main/res/values/strings.xml                           # Drawer label + description strings
Android/src/server/src/main/kotlin/com/lumen/server/Application.kt        # Register phoneRoutes() + start enricher
Android/src/server/src/main/kotlin/com/lumen/server/di/ServerModule.kt    # Provide repo + enricher
Android/src/server/src/main/kotlin/com/lumen/server/db/DatabaseFactory.kt # Create phone_events + JSONB column
```

---

## Conventions for every task

- **Commit after every task** — small, self-contained commits with the task number in the message.
- **Tabs for indentation** in all new Kotlin files (matches the existing server code; the existing app code is mixed but new files in `phonedata/` use tabs uniformly).
- **No comments unless they explain a non-obvious WHY.** Self-documenting names.
- **Strict typing** — no `Any?`, no `Map<String, Any>` payloads outside the JSONB boundary.
- **No new framework**. Koin only, Exposed only, Room only, Ktor only.
- **Run the relevant test command after every implementation step.** Don't batch.

---

# Task 1: Add dependencies to the version catalog

**Files:**
- Modify: `Android/src/gradle/libs.versions.toml`

- [ ] **Step 1: Add version pins for Room, Robolectric, Testcontainers, kotlin-test**

In the `[versions]` block, add:

```toml
room = "2.6.1"
robolectric = "4.13"
testcontainers = "1.20.4"
kotlinTest = "2.2.0"
exposedJson = "0.44.1"
```

- [ ] **Step 2: Add the matching `[libraries]` entries**

In the `[libraries]` block, add:

```toml
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
androidx-room-testing = { group = "androidx.room", name = "room-testing", version.ref = "room" }
robolectric = { group = "org.robolectric", name = "robolectric", version.ref = "robolectric" }
testcontainers-postgres = { group = "org.testcontainers", name = "postgresql", version.ref = "testcontainers" }
testcontainers-junit = { group = "org.testcontainers", name = "junit-jupiter", version.ref = "testcontainers" }
kotlin-test = { group = "org.jetbrains.kotlin", name = "kotlin-test", version.ref = "kotlinTest" }
ktor-server-test-host = { group = "io.ktor", name = "ktor-server-test-host", version.ref = "ktor" }
exposed-json = { group = "org.jetbrains.exposed", name = "exposed-json", version.ref = "exposedJson" }
```

- [ ] **Step 3: Verify the catalog still parses**

Run from `Android/src/`:
```
./gradlew help -q
```
Expected: command exits 0 with no catalog errors.

- [ ] **Step 4: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/gradle/libs.versions.toml
git commit -m "phonedata(deps): add Room, Robolectric, Testcontainers, exposed-json to version catalog"
```

---

# Task 2: Wire new server test deps

**Files:**
- Modify: `Android/src/server/build.gradle.kts`

- [ ] **Step 1: Add the JUnit5 + ktor test host + Testcontainers + exposed-json dependencies**

Append the following inside the `dependencies { }` block in `Android/src/server/build.gradle.kts`, after the `kotlinx` line (line 45):

```kotlin
    // JSONB support for Exposed
    implementation(libs.exposed.json)

    // Tests
    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.testcontainers.postgres)
    testImplementation(libs.testcontainers.junit)
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.2")
```

- [ ] **Step 2: Tell Gradle the server module uses JUnit5**

Append, before the closing brace of the file:

```kotlin
tasks.test {
    useJUnitPlatform()
}
```

- [ ] **Step 3: Verify the server still builds**

From `Android/src/`:
```
./gradlew :server:compileKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/build.gradle.kts
git commit -m "phonedata(server): add test deps (kotlin-test, ktor-test-host, testcontainers, exposed-json)"
```

---

# Task 3: Wire new app deps (Room + Ktor client)

**Files:**
- Modify: `Android/src/app/build.gradle.kts`

- [ ] **Step 1: Add Room + Ktor client + test deps to the app module**

In `Android/src/app/build.gradle.kts`, inside the `dependencies { }` block, after the existing `implementation(libs.androidx.work.runtime)` line, add:

```kotlin
  // Room (phone data outbox)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // Ktor client (talks to lumen-server over the tailnet)
  implementation(libs.ktor.client.core)
  implementation(libs.ktor.client.cio)
  implementation(libs.ktor.client.content.negotiation)
  implementation(libs.ktor.serialization.kotlinx.json)

  // Phone data tests
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.androidx.room.testing)
  testImplementation(libs.robolectric)
  testImplementation(libs.ktor.client.mock)
```

- [ ] **Step 2: Tell Robolectric where the manifest lives**

Inside the `android { }` block in the same file, before the closing brace, add:

```kotlin
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
    }
  }
```

- [ ] **Step 3: Verify the app module builds**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:assembleDebug -q
```
Expected: BUILD SUCCESSFUL. (May take a few minutes the first time.)

- [ ] **Step 4: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/build.gradle.kts
git commit -m "phonedata(app): add Room, Ktor client, Robolectric, coroutines-test"
```

---

# Task 4: Server — `PhoneEvents` table + JSONB column wiring

**Files:**
- Create: `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEvents.kt`
- Modify: `Android/src/server/src/main/kotlin/com/lumen/server/db/DatabaseFactory.kt`

- [ ] **Step 1: Create the PhoneEvents table file**

The `payload` column uses Exposed's `exposed-json` `jsonb<T>` extension (the dependency was added in Task 2). This sidesteps raw SQL entirely and parameter-binds the JSON safely — important because the payload contains user content (SMS bodies, notification text).

Create `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEvents.kt`:

```kotlin
package com.lumen.server.phonedata

import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.json.jsonb
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp

private val phoneJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

object PhoneEvents : Table("phone_events") {
	val id = varchar("id", 36)
	val source = varchar("source", 32)
	val eventHash = varchar("event_hash", 64).uniqueIndex()
	val deviceId = varchar("device_id", 64)
	val capturedAt = timestamp("captured_at")
	val ingestedAt = timestamp("ingested_at")
	val memoryProcessed = bool("memory_processed").default(false)
	val memoryAttempts = integer("memory_attempts").default(0)
	val payload = jsonb<Map<String, String>>("payload", phoneJson)

	override val primaryKey = PrimaryKey(id)
}
```

- [ ] **Step 2: Extend `DatabaseFactory.init()` to create the table and indices**

The jsonb column is now part of the Exposed schema, so `SchemaUtils.create()` adds the `payload jsonb NOT NULL` column for us — no raw `ALTER TABLE` needed. We still want the two performance indices.

In `Android/src/server/src/main/kotlin/com/lumen/server/db/DatabaseFactory.kt`, modify the `transaction { }` block (lines 35–63). After the existing `CREATE INDEX … memories_embedding_idx` block but still inside the `transaction { }`, add:

```kotlin
			SchemaUtils.create(com.lumen.server.phonedata.PhoneEvents)

			exec(
				"""
				CREATE INDEX IF NOT EXISTS phone_events_source_captured_idx
				ON phone_events (source, captured_at DESC)
				""".trimIndent()
			)

			exec(
				"""
				CREATE INDEX IF NOT EXISTS phone_events_memory_unprocessed_idx
				ON phone_events (memory_processed, source)
				WHERE memory_processed = false
				""".trimIndent()
			)
```

- [ ] **Step 3: Verify the server compiles**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:compileKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEvents.kt \
        Android/src/server/src/main/kotlin/com/lumen/server/db/DatabaseFactory.kt
git commit -m "phonedata(server): add phone_events table with JSONB payload + indices"
```

---

# Task 5: Server — Wire-format DTOs

**Files:**
- Create: `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEventDto.kt`

- [ ] **Step 1: Create the DTOs**

Create the file with these `@Serializable` classes that the phone and the routes both speak:

```kotlin
package com.lumen.server.phonedata

import kotlinx.serialization.Serializable

@Serializable
data class PhoneEventDto(
	val id: String,
	val source: String,
	val eventHash: String,
	val deviceId: String,
	val capturedAtEpochMs: Long,
	val payload: Map<String, String>,
)

@Serializable
data class PhoneEventBatch(
	val events: List<PhoneEventDto>,
)

@Serializable
data class PhoneEventBatchAck(
	val accepted: Int,
	val duplicates: Int,
	val rejected: List<PhoneEventRejection> = emptyList(),
)

@Serializable
data class PhoneEventRejection(
	val eventHash: String,
	val reason: String,
)

@Serializable
data class PhoneSourceStatus(
	val source: String,
	val count: Long,
	val lastCapturedAtEpochMs: Long?,
	val lastIngestedAtEpochMs: Long?,
)

@Serializable
data class PhoneStatusResponse(
	val sources: List<PhoneSourceStatus>,
)
```

`payload` is `Map<String, String>` rather than arbitrary JSON because Kotlin serialization handles it natively without polymorphic config and every event's payload fits comfortably as flat strings (SMS body, sender, timestamp-as-string, etc).

- [ ] **Step 2: Verify it compiles**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:compileKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEventDto.kt
git commit -m "phonedata(server): add wire-format DTOs (events, batch, ack, status)"
```

---

# Task 6: Server — `PhoneEventRepository` (interface + Postgres impl + tests)

**Files:**
- Create: `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEventRepository.kt`
- Test: `Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneEventRepositoryTest.kt`

- [ ] **Step 1: Write the failing repository test**

Create `Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneEventRepositoryTest.kt`:

```kotlin
package com.lumen.server.phonedata

import com.lumen.server.db.DatabaseFactory
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PhoneEventRepositoryTest {

	private val pg = PostgreSQLContainer(
		DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres")
	).withDatabaseName("lumen_test").withUsername("lumen").withPassword("lumen")

	private lateinit var repo: PhoneEventRepository

	@BeforeAll
	fun setUp() {
		pg.start()
		Database.connect(pg.jdbcUrl, user = pg.username, password = pg.password)
		transaction {
			SchemaUtils.create(PhoneEvents)  // jsonb payload column is created by Exposed from the column type
		}
		repo = PostgresPhoneEventRepository()
	}

	@AfterAll
	fun tearDown() {
		pg.stop()
	}

	@Test
	fun `upsertBatch inserts new events and reports duplicates`() {
		val events = listOf(
			phoneEvent(hash = "h1", source = "sms"),
			phoneEvent(hash = "h2", source = "sms"),
		)
		val first = repo.upsertBatch("dev1", events)
		assertEquals(2, first.accepted)
		assertEquals(0, first.duplicates)

		val second = repo.upsertBatch("dev1", events)
		assertEquals(0, second.accepted)
		assertEquals(2, second.duplicates)
	}

	@Test
	fun `status returns per-source counts and last captured`() {
		repo.upsertBatch("dev1", listOf(
			phoneEvent(hash = "s1", source = "sms", capturedAtEpochMs = 1_000),
			phoneEvent(hash = "s2", source = "sms", capturedAtEpochMs = 2_000),
			phoneEvent(hash = "c1", source = "calllog", capturedAtEpochMs = 1_500),
		))
		val status = repo.status()
		val sms = status.first { it.source == "sms" }
		val calls = status.first { it.source == "calllog" }
		assertEquals(2, sms.count)
		assertEquals(2_000, sms.lastCapturedAtEpochMs)
		assertEquals(1, calls.count)
	}

	@Test
	fun `claimUnprocessedMemoryWorthy returns rows then marks them processed`() {
		repo.upsertBatch("dev1", listOf(
			phoneEvent(hash = "m1", source = "sms"),
			phoneEvent(hash = "m2", source = "calllog"),  // not memory-worthy
			phoneEvent(hash = "m3", source = "notification"),
		))
		val claimed = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(2, claimed.size)
		assertTrue(claimed.all { it.source in setOf("sms", "notification") })
		assertEquals("hello", claimed.first().payload["body"])

		repo.markMemoryProcessed(claimed.map { it.id })

		val none = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(0, none.size)
	}

	@Test
	fun `bumpMemoryAttempts increments and stops claiming after 3`() {
		repo.upsertBatch("dev1", listOf(phoneEvent(hash = "b1", source = "sms")))
		val first = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(1, first.size)
		repo.bumpMemoryAttempts(first.map { it.id })
		repo.bumpMemoryAttempts(first.map { it.id })
		repo.bumpMemoryAttempts(first.map { it.id })
		val afterCap = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(0, afterCap.size)
	}

	private fun phoneEvent(
		hash: String,
		source: String,
		capturedAtEpochMs: Long = 1_000,
	) = PhoneEventDto(
		id = java.util.UUID.randomUUID().toString(),
		source = source,
		eventHash = hash,
		deviceId = "dev1",
		capturedAtEpochMs = capturedAtEpochMs,
		payload = mapOf("body" to "hello"),
	)
}
```

- [ ] **Step 2: Run the test to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:test --tests 'com.lumen.server.phonedata.PhoneEventRepositoryTest' -q
```
Expected: FAIL with "PhoneEventRepository not defined" / unresolved reference.

- [ ] **Step 3: Write the implementation**

Create `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEventRepository.kt`:

```kotlin
package com.lumen.server.phonedata

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.count
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.max
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update

private val MEMORY_WORTHY_SOURCES = setOf("sms", "notification", "calendar")

interface PhoneEventRepository {
	fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck
	fun status(): List<PhoneSourceStatus>
	fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent>
	fun markMemoryProcessed(ids: List<String>)
	fun bumpMemoryAttempts(ids: List<String>)
}

data class StoredPhoneEvent(
	val id: String,
	val source: String,
	val eventHash: String,
	val payload: Map<String, String>,
)

class PostgresPhoneEventRepository : PhoneEventRepository {

	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck = transaction {
		var accepted = 0
		val now = Clock.System.now()
		for (e in events) {
			val inserted = PhoneEvents.insertIgnore { row ->
				row[PhoneEvents.id] = e.id
				row[PhoneEvents.eventSource] = e.source
				row[PhoneEvents.eventHash] = e.eventHash
				row[PhoneEvents.deviceId] = deviceId
				row[PhoneEvents.capturedAt] = Instant.fromEpochMilliseconds(e.capturedAtEpochMs)
				row[PhoneEvents.ingestedAt] = now
				row[PhoneEvents.memoryProcessed] = false
				row[PhoneEvents.memoryAttempts] = 0
				row[PhoneEvents.payload] = e.payload
			}.insertedCount
			if (inserted > 0) accepted++
		}
		PhoneEventBatchAck(
			accepted = accepted,
			duplicates = events.size - accepted,
		)
	}

	override fun status(): List<PhoneSourceStatus> = transaction {
		val countCol = PhoneEvents.id.count()
		val maxCaptured = PhoneEvents.capturedAt.max()
		val maxIngested = PhoneEvents.ingestedAt.max()
		PhoneEvents
			.slice(PhoneEvents.eventSource, countCol, maxCaptured, maxIngested)
			.selectAll()
			.groupBy(PhoneEvents.eventSource)
			.map { row ->
				PhoneSourceStatus(
					source = row[PhoneEvents.eventSource],
					count = row[countCol],
					lastCapturedAtEpochMs = row[maxCaptured]?.toEpochMilliseconds(),
					lastIngestedAtEpochMs = row[maxIngested]?.toEpochMilliseconds(),
				)
			}
	}

	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> = transaction {
		PhoneEvents
			.select {
				(PhoneEvents.memoryProcessed eq false) and
					(PhoneEvents.eventSource inList MEMORY_WORTHY_SOURCES.toList()) and
					(PhoneEvents.memoryAttempts less 3)
			}
			.orderBy(PhoneEvents.ingestedAt to SortOrder.ASC)
			.limit(limit)
			.map { row ->
				StoredPhoneEvent(
					id = row[PhoneEvents.id],
					source = row[PhoneEvents.eventSource],
					eventHash = row[PhoneEvents.eventHash],
					payload = row[PhoneEvents.payload],
				)
			}
	}

	override fun markMemoryProcessed(ids: List<String>) {
		if (ids.isEmpty()) return
		transaction {
			PhoneEvents.update({ PhoneEvents.id inList ids }) {
				it[memoryProcessed] = true
			}
		}
	}

	override fun bumpMemoryAttempts(ids: List<String>) {
		if (ids.isEmpty()) return
		transaction {
			// Two-step read-then-write avoids needing a SQL expression for `attempts + 1`
			// in this version of Exposed; the rows are tiny so this is fine.
			val current = PhoneEvents
				.slice(PhoneEvents.id, PhoneEvents.memoryAttempts)
				.select { PhoneEvents.id inList ids }
				.associate { it[PhoneEvents.id] to it[PhoneEvents.memoryAttempts] }
			for ((id, attempts) in current) {
				PhoneEvents.update({ PhoneEvents.id eq id }) {
					it[memoryAttempts] = attempts + 1
				}
			}
		}
	}
}
```

Now everything is pure Exposed — no raw SQL with user content, no parameter-binding gotchas. The `payload` round-trips as `Map<String, String>` automatically because the `jsonb<Map<String, String>>` column type from Task 4 carries the serializer.

- [ ] **Step 4: Run the test to verify it passes**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:test --tests 'com.lumen.server.phonedata.PhoneEventRepositoryTest' -q
```
Expected: PASS (3 tests). Requires Docker daemon for Testcontainers.

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEventRepository.kt \
        Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneEventRepositoryTest.kt
git commit -m "phonedata(server): add PhoneEventRepository with idempotent upsert + status + memory-claim"
```

---

# Task 7: Server — `PhoneRoutes` (POST /api/phone/events, GET /api/phone/status)

**Files:**
- Create: `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneRoutes.kt`
- Test: `Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneRoutesTest.kt`

- [ ] **Step 1: Write the failing route test**

Create `Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneRoutesTest.kt`:

```kotlin
package com.lumen.server.phonedata

import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.assertEquals

private const val TEST_TOKEN = "test-bearer"

class PhoneRoutesTest {

	@Test
	fun `POST events with valid token returns ack and stores events`() = testApplication {
		val fakeRepo = FakePhoneEventRepository()
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { fakeRepo } }) }
			install(ContentNegotiation) { json(Json { encodeDefaults = true }) }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient {
			install(ClientContentNegotiation) { json() }
		}

		val batch = PhoneEventBatch(
			events = listOf(
				PhoneEventDto("id1", "sms", "h1", "dev1", 1_000, mapOf("body" to "hi")),
				PhoneEventDto("id2", "sms", "h2", "dev1", 2_000, mapOf("body" to "yo")),
			),
		)
		val resp = client.post("/api/phone/events") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(batch)
		}
		assertEquals(HttpStatusCode.OK, resp.status)
		val ack: PhoneEventBatchAck = resp.body()
		assertEquals(2, ack.accepted)
		assertEquals(0, ack.duplicates)
		assertEquals(2, fakeRepo.upserted.sumOf { it.size })
	}

	@Test
	fun `POST events without token returns 401`() = testApplication {
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { FakePhoneEventRepository() } }) }
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val resp = createClient { install(ClientContentNegotiation) { json() } }
			.post("/api/phone/events") {
				contentType(ContentType.Application.Json)
				setBody(PhoneEventBatch(emptyList()))
			}
		assertEquals(HttpStatusCode.Unauthorized, resp.status)
	}

	@Test
	fun `GET status returns per-source rows`() = testApplication {
		val fakeRepo = FakePhoneEventRepository().apply {
			statusOverride = listOf(
				PhoneSourceStatus("sms", 5, 100, 200),
				PhoneSourceStatus("notification", 3, null, null),
			)
		}
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { fakeRepo } }) }
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val resp = createClient { install(ClientContentNegotiation) { json() } }
			.get("/api/phone/status") {
				headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			}
		assertEquals(HttpStatusCode.OK, resp.status)
		val status: PhoneStatusResponse = resp.body()
		assertEquals(2, status.sources.size)
		assertEquals(5, status.sources.first { it.source == "sms" }.count)
	}
}

class FakePhoneEventRepository : PhoneEventRepository {
	val upserted = mutableListOf<List<PhoneEventDto>>()
	var statusOverride: List<PhoneSourceStatus> = emptyList()
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck {
		upserted += events
		return PhoneEventBatchAck(accepted = events.size, duplicates = 0)
	}
	override fun status(): List<PhoneSourceStatus> = statusOverride
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> = emptyList()
	override fun markMemoryProcessed(ids: List<String>) {}
	override fun bumpMemoryAttempts(ids: List<String>) {}
}
```

- [ ] **Step 2: Run the test to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:test --tests 'com.lumen.server.phonedata.PhoneRoutesTest' -q
```
Expected: FAIL with "phoneRoutes not defined".

- [ ] **Step 3: Write the implementation**

Create `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneRoutes.kt`:

```kotlin
package com.lumen.server.phonedata

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.koin.ktor.ext.inject

private const val MAX_BATCH_BYTES = 1_000_000  // 1 MB cap; matches the spec

fun Route.phoneRoutes(token: String) {
	val repo by inject<PhoneEventRepository>()

	route("/api/phone") {

		post("/events") {
			if (!authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@post
			}
			val deviceId = call.request.headers["X-Lumen-Device-Id"] ?: "unknown"
			val batch = try {
				call.receive<PhoneEventBatch>()
			} catch (t: Throwable) {
				call.respondText("""{"error":"malformed batch: ${t.message}"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			val rejected = mutableListOf<PhoneEventRejection>()
			val valid = batch.events.filter { e ->
				val ok = e.id.isNotBlank() && e.source.isNotBlank() && e.eventHash.length in 1..64
				if (!ok) rejected += PhoneEventRejection(e.eventHash, "missing required fields")
				ok
			}
			val ack = repo.upsertBatch(deviceId, valid)
			call.respond(ack.copy(rejected = rejected))
		}

		get("/status") {
			if (!authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@get
			}
			call.respond(PhoneStatusResponse(sources = repo.status()))
		}
	}
}

private fun io.ktor.server.application.ApplicationCall.authorized(expected: String): Boolean {
	val header = request.headers[HttpHeaders.Authorization] ?: return false
	val provided = header.removePrefix("Bearer ").trim()
	return provided == expected
}
```

- [ ] **Step 4: Run the test to verify it passes**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:test --tests 'com.lumen.server.phonedata.PhoneRoutesTest' -q
```
Expected: PASS (3 tests).

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneRoutes.kt \
        Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneRoutesTest.kt
git commit -m "phonedata(server): add /api/phone/{events,status} routes with bearer auth"
```

---

# Task 8: Server — `PhoneMemoryEnricher` (background coroutine, reuses existing services)

**Files:**
- Create: `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricher.kt`
- Test: `Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricherTest.kt`

- [ ] **Step 1: Write the failing test**

The real `MemoryRepository` interface (in `Android/src/shared/src/commonMain/kotlin/com/lumen/shared/repository/MemoryRepository.kt`) is:
```kotlin
interface MemoryRepository {
    suspend fun store(entry: MemoryEntry, embedding: FloatArray)
    suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int = 10): List<MemoryEntry>
    suspend fun listAll(): List<MemoryEntry>
    suspend fun delete(id: String)
    suspend fun deleteByConversation(conversationId: String)
}
```
And `MemoryEntry` has fields `id, content, sourceConversationId, createdAt: Instant` — no embedding column on the entity (the embedding goes to the pgvector column via raw SQL inside `store`). And `EmbeddingService.embed(text)` returns `FloatArray?` (nullable on failure). The test and the enricher both have to honor those contracts.

Create `Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricherTest.kt`:

```kotlin
package com.lumen.server.phonedata

import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneMemoryEnricherTest {

	@Test
	fun `processOnce embeds memory-worthy events and marks them processed`() = runTest {
		val repo = FakePhoneEventRepository().apply {
			memoryWorthyOverride = listOf(
				StoredPhoneEvent("e1", "sms", "h1", mapOf("body" to "buy milk", "sender" to "Mom")),
				StoredPhoneEvent("e2", "notification", "h2", mapOf("text" to "Slack: standup at 10")),
			)
		}
		val memoryRepo = FakeMemoryRepository()
		val embed = FakeEmbedder()
		val enricher = PhoneMemoryEnricher(repo, memoryRepo, embed)

		enricher.processOnce(batchSize = 10)

		assertEquals(2, memoryRepo.stored.size)
		assertTrue(memoryRepo.stored.all { (_, vec) -> vec.size == 768 })
		assertTrue(memoryRepo.stored.first().first.sourceConversationId!!.startsWith("phone:"))
		assertEquals(listOf("e1", "e2").sorted(), repo.markedProcessed.sorted())
	}

	@Test
	fun `processOnce skips events whose embedder returns null and bumps attempts`() = runTest {
		val repo = FakePhoneEventRepository().apply {
			memoryWorthyOverride = listOf(
				StoredPhoneEvent("e1", "sms", "h1", mapOf("body" to "hi")),
				StoredPhoneEvent("e2", "sms", "h2", mapOf("body" to "poison")),
			)
		}
		val memoryRepo = FakeMemoryRepository()
		val embed = FakeEmbedder(returnNullFor = setOf("poison"))
		val enricher = PhoneMemoryEnricher(repo, memoryRepo, embed)

		enricher.processOnce(batchSize = 10)

		assertEquals(1, memoryRepo.stored.size)
		assertEquals(listOf("e1"), repo.markedProcessed)
		assertEquals(listOf("e2"), repo.bumpedAttempts)
	}

	@Test
	fun `processOnce skips events whose embedder throws and bumps attempts`() = runTest {
		val repo = FakePhoneEventRepository().apply {
			memoryWorthyOverride = listOf(
				StoredPhoneEvent("e1", "sms", "h1", mapOf("body" to "boom")),
			)
		}
		val memoryRepo = FakeMemoryRepository()
		val embed = FakeEmbedder(throwFor = setOf("boom"))
		val enricher = PhoneMemoryEnricher(repo, memoryRepo, embed)

		enricher.processOnce(batchSize = 10)

		assertEquals(0, memoryRepo.stored.size)
		assertEquals(listOf("e1"), repo.bumpedAttempts)
	}
}

private class FakePhoneEventRepository : PhoneEventRepository {
	var memoryWorthyOverride: List<StoredPhoneEvent> = emptyList()
	val markedProcessed = mutableListOf<String>()
	val bumpedAttempts = mutableListOf<String>()
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>) =
		PhoneEventBatchAck(events.size, 0)
	override fun status(): List<PhoneSourceStatus> = emptyList()
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> {
		val out = memoryWorthyOverride
		memoryWorthyOverride = emptyList()
		return out
	}
	override fun markMemoryProcessed(ids: List<String>) { markedProcessed += ids }
	override fun bumpMemoryAttempts(ids: List<String>) { bumpedAttempts += ids }
}

private class FakeMemoryRepository : MemoryRepository {
	val stored = mutableListOf<Pair<MemoryEntry, FloatArray>>()
	override suspend fun store(entry: MemoryEntry, embedding: FloatArray) {
		stored += entry to embedding
	}
	override suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int): List<MemoryEntry> =
		stored.map { it.first }
	override suspend fun listAll(): List<MemoryEntry> = stored.map { it.first }
	override suspend fun delete(id: String) { stored.removeAll { it.first.id == id } }
	override suspend fun deleteByConversation(conversationId: String) {}
}

private class FakeEmbedder(
	private val returnNullFor: Set<String> = emptySet(),
	private val throwFor: Set<String> = emptySet(),
) : PhoneMemoryEnricher.Embedder {
	override suspend fun embed(text: String): FloatArray? {
		if (throwFor.any { text.contains(it) }) error("boom")
		if (returnNullFor.any { text.contains(it) }) return null
		return FloatArray(768) { 0.1f }
	}
}
```

- [ ] **Step 2: Run the test to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:test --tests 'com.lumen.server.phonedata.PhoneMemoryEnricherTest' -q
```
Expected: FAIL.

- [ ] **Step 3: Write the implementation**

Create `Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricher.kt`:

```kotlin
package com.lumen.server.phonedata

import com.lumen.server.service.EmbeddingService
import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import org.slf4j.LoggerFactory
import java.util.UUID

class PhoneMemoryEnricher(
	private val phoneRepo: PhoneEventRepository,
	private val memoryRepo: MemoryRepository,
	private val embedder: Embedder,
	private val tickMillis: Long = 30_000,
	private val defaultBatchSize: Int = 100,
) {
	private val logger = LoggerFactory.getLogger(PhoneMemoryEnricher::class.java)

	interface Embedder {
		suspend fun embed(text: String): FloatArray?
	}

	fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
		while (isActive) {
			runCatching { processOnce(defaultBatchSize) }
				.onFailure { logger.warn("phone memory enricher tick failed", it) }
			delay(tickMillis)
		}
	}

	suspend fun processOnce(batchSize: Int) {
		val rows = phoneRepo.claimUnprocessedMemoryWorthy(batchSize)
		if (rows.isEmpty()) return
		val processed = mutableListOf<String>()
		val failed = mutableListOf<String>()
		for (row in rows) {
			try {
				val text = extractText(row)
				if (text == null) {
					processed += row.id  // unprocessable shape — don't retry it forever
					continue
				}
				val vector = embedder.embed(text)
				if (vector == null) {
					failed += row.id
					continue
				}
				memoryRepo.store(
					entry = MemoryEntry(
						id = UUID.randomUUID().toString(),
						content = text,
						sourceConversationId = "phone:${row.source}:${row.id}",
						createdAt = Clock.System.now(),
					),
					embedding = vector,
				)
				processed += row.id
			} catch (t: Throwable) {
				logger.warn("failed to enrich phone event ${row.id}", t)
				failed += row.id
			}
		}
		phoneRepo.markMemoryProcessed(processed)
		phoneRepo.bumpMemoryAttempts(failed)
	}

	private fun extractText(row: StoredPhoneEvent): String? {
		val pickKey = when (row.source) {
			"sms" -> "body"
			"notification" -> "text"
			"calendar" -> "title"
			else -> return null
		}
		return row.payload[pickKey]?.takeIf { it.isNotBlank() }
	}
}

class EmbeddingServiceAdapter(private val service: EmbeddingService) : PhoneMemoryEnricher.Embedder {
	override suspend fun embed(text: String): FloatArray? = service.embed(text)
}
```

Notes on the contracts this matches:
- `EmbeddingService.embed(text)` is `suspend fun embed(text: String): FloatArray?` — null on failure, so the adapter just passes the nullability through.
- `MemoryRepository.store(entry: MemoryEntry, embedding: FloatArray)` — embedding is a *separate* argument, not a field on `MemoryEntry`.
- `MemoryEntry.createdAt: Instant` (kotlinx-datetime), so `Clock.System.now()` returns the right type directly.

- [ ] **Step 4: Run the test to verify it passes**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:test --tests 'com.lumen.server.phonedata.PhoneMemoryEnricherTest' -q
```
Expected: PASS (2 tests).

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricher.kt \
        Android/src/server/src/test/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricherTest.kt
git commit -m "phonedata(server): add PhoneMemoryEnricher background coroutine reusing EmbeddingService"
```

---

# Task 9: Server — Wire phonedata into Application + ServerModule

**Files:**
- Modify: `Android/src/server/src/main/kotlin/com/lumen/server/di/ServerModule.kt`
- Modify: `Android/src/server/src/main/kotlin/com/lumen/server/Application.kt`

- [ ] **Step 1: Add Koin bindings**

In `ServerModule.kt`, add to the `module { }` block (after the `MemoryExtractionService` line, around line 42):

```kotlin
	single<com.lumen.server.phonedata.PhoneEventRepository> { com.lumen.server.phonedata.PostgresPhoneEventRepository() }
	single { com.lumen.server.phonedata.EmbeddingServiceAdapter(get()) }
	single { com.lumen.server.phonedata.PhoneMemoryEnricher(get(), get(), get<com.lumen.server.phonedata.EmbeddingServiceAdapter>()) }
```

- [ ] **Step 2: Wire the routes and start the enricher**

In `Application.kt`, add at the top with the other route imports:

```kotlin
import com.lumen.server.phonedata.PhoneMemoryEnricher
import com.lumen.server.phonedata.phoneRoutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.ktor.ext.get as koinGet
```

Inside `Application.configureServer()`, after `dbFactory.init()` (line 80), add:

```kotlin
	val phoneToken = System.getenv("PHONE_DATA_TOKEN") ?: error("PHONE_DATA_TOKEN env var required")
	val enricher = koinGet<PhoneMemoryEnricher>()
	enricher.start(CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.IO))
	logger.info("Phone memory enricher started")
```

In the `routing { }` block (around line 82–90), add the new route call after `modelRoutes()`:

```kotlin
		phoneRoutes(token = phoneToken)
```

- [ ] **Step 3: Update docker-compose to pass the token env var**

Modify `/home/rileyt/Instance ai/docker-compose.yml`. In the `lumen-server.environment` block, add:

```yaml
      PHONE_DATA_TOKEN: ${PHONE_DATA_TOKEN:-changeme-set-this-via-env}
```

- [ ] **Step 4: Verify the server starts up cleanly**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :server:compileKotlin :server:test -q
```
Expected: BUILD SUCCESSFUL, all tests still pass.

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/server/src/main/kotlin/com/lumen/server/di/ServerModule.kt \
        Android/src/server/src/main/kotlin/com/lumen/server/Application.kt \
        docker-compose.yml
git commit -m "phonedata(server): wire phoneRoutes + PhoneMemoryEnricher into Application/ServerModule"
```

---

# Task 10: Phone — Outbox Room database, entity, and DAO

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/PendingEventEntity.kt`
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/PendingEventDao.kt`
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/OutboxDatabase.kt`
- Test: `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/outbox/PendingEventDaoTest.kt`

- [ ] **Step 1: Write the failing DAO test**

Create `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/outbox/PendingEventDaoTest.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.outbox

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PendingEventDaoTest {

	private lateinit var db: OutboxDatabase
	private lateinit var dao: PendingEventDao

	@Before
	fun setUp() {
		db = Room.inMemoryDatabaseBuilder(
			ApplicationProvider.getApplicationContext(),
			OutboxDatabase::class.java,
		).allowMainThreadQueries().build()
		dao = db.pendingEventDao()
	}

	@After
	fun tearDown() {
		db.close()
	}

	@Test
	fun `insertIgnore dedupes by event hash`() = runTest {
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))  // duplicate hash
		dao.insertIgnore(pending("h2", "sms", capturedAt = 2_000))

		val all = dao.peek(limit = 100)
		assertEquals(2, all.size)
	}

	@Test
	fun `peek returns events ordered by capturedAt ascending`() = runTest {
		dao.insertIgnore(pending("h2", "sms", capturedAt = 2_000))
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		dao.insertIgnore(pending("h3", "sms", capturedAt = 3_000))

		val all = dao.peek(limit = 100)
		assertEquals(listOf("h1", "h2", "h3"), all.map { it.eventHash })
	}

	@Test
	fun `deleteByIds removes only the specified rows`() = runTest {
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		dao.insertIgnore(pending("h2", "sms", capturedAt = 2_000))
		val rows = dao.peek(100)
		dao.deleteByIds(listOf(rows[0].id))
		val remaining = dao.peek(100)
		assertEquals(1, remaining.size)
		assertEquals("h2", remaining.first().eventHash)
	}

	@Test
	fun `pendingCount reflects current rows`() = runTest {
		assertEquals(0, dao.pendingCount())
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		assertEquals(1, dao.pendingCount())
	}

	private fun pending(hash: String, source: String, capturedAt: Long) = PendingEventEntity(
		id = java.util.UUID.randomUUID().toString(),
		source = source,
		eventHash = hash,
		capturedAtEpochMs = capturedAt,
		payloadJson = """{"body":"x"}""",
		attempts = 0,
		lastError = null,
	)
}
```

- [ ] **Step 2: Run the test to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.outbox.PendingEventDaoTest' -q
```
Expected: FAIL with unresolved references.

- [ ] **Step 3: Write the entity**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/PendingEventEntity.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.outbox

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
	tableName = "pending_events",
	indices = [
		Index(value = ["eventHash"], unique = true),
		Index(value = ["capturedAtEpochMs"]),
	],
)
data class PendingEventEntity(
	@PrimaryKey val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val payloadJson: String,
	val attempts: Int,
	val lastError: String?,
)
```

- [ ] **Step 4: Write the DAO**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/PendingEventDao.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.outbox

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingEventDao {

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertIgnore(event: PendingEventEntity)

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertIgnoreAll(events: List<PendingEventEntity>)

	@Query("SELECT * FROM pending_events ORDER BY capturedAtEpochMs ASC LIMIT :limit")
	suspend fun peek(limit: Int): List<PendingEventEntity>

	@Query("DELETE FROM pending_events WHERE id IN (:ids)")
	suspend fun deleteByIds(ids: List<String>)

	@Query("SELECT COUNT(*) FROM pending_events")
	suspend fun pendingCount(): Int

	@Query("SELECT COUNT(*) FROM pending_events")
	fun pendingCountFlow(): Flow<Int>
}
```

- [ ] **Step 5: Write the database**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/OutboxDatabase.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.outbox

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
	entities = [PendingEventEntity::class],
	version = 1,
	exportSchema = false,
)
abstract class OutboxDatabase : RoomDatabase() {
	abstract fun pendingEventDao(): PendingEventDao

	companion object {
		fun create(context: Context): OutboxDatabase =
			Room.databaseBuilder(context, OutboxDatabase::class.java, "phonedata_outbox.db").build()
	}
}
```

- [ ] **Step 6: Run the tests to verify they pass**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.outbox.PendingEventDaoTest' -q
```
Expected: PASS (4 tests).

- [ ] **Step 7: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/outbox/ \
        Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/outbox/
git commit -m "phonedata(app): add Room outbox (PendingEventEntity, Dao, OutboxDatabase) with insert-ignore dedupe"
```

---

# Task 11: Phone — `Collector` interface + `RawEvent`

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/Collector.kt`

- [ ] **Step 1: Create the file**

```kotlin
package com.google.ai.edge.gallery.phonedata

import kotlinx.coroutines.flow.Flow

data class RawEvent(
	val source: String,
	val naturalId: String,
	val capturedAtEpochMs: Long,
	val payload: Map<String, String>,
) {
	val eventHash: String by lazy {
		val raw = "$source|$naturalId|$capturedAtEpochMs"
		java.security.MessageDigest.getInstance("SHA-256")
			.digest(raw.toByteArray())
			.joinToString("") { "%02x".format(it) }
	}
}

enum class CollectorState { READY, PAUSED_PERMISSION, ERROR }

interface Collector {
	val source: String
	val state: CollectorState
	suspend fun backfill(): Flow<RawEvent>
	fun observe(): Flow<RawEvent>
}
```

- [ ] **Step 2: Verify it compiles**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/Collector.kt
git commit -m "phonedata(app): add Collector interface, RawEvent with hash, CollectorState enum"
```

---

# Task 12: Phone — `SmsCollector` (Phase 1's only collector)

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/collectors/SmsCollector.kt`
- Test: `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/collectors/SmsCollectorTest.kt`

- [ ] **Step 1: Write the failing test**

Create `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/collectors/SmsCollectorTest.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.collectors

import android.content.ContentResolver
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import com.google.ai.edge.gallery.phonedata.CollectorState
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)  // bypass GalleryApplication.startKoin() in tests
class SmsCollectorTest {

	private lateinit var resolver: ContentResolver
	private lateinit var collector: SmsCollector

	@Before
	fun setUp() {
		val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
		resolver = ctx.contentResolver
		collector = SmsCollector(ctx)
	}

	@Test
	fun `backfill emits one event per SMS row`() = runTest {
		val cursor = MatrixCursor(arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE)).apply {
			addRow(arrayOf<Any>(1L, "+15551234", "hi", 1_000L, Telephony.Sms.MESSAGE_TYPE_INBOX))
			addRow(arrayOf<Any>(2L, "+15555678", "hello", 2_000L, Telephony.Sms.MESSAGE_TYPE_SENT))
		}
		ShadowContentResolver.registerProviderInternal(
			Telephony.Sms.CONTENT_URI.authority!!,
			TestSmsProvider(cursor),
			false,
		)

		val events = collector.backfill().toList()
		assertEquals(2, events.size)
		assertEquals("sms", events[0].source)
		assertEquals("hi", events[0].payload["body"])
		assertEquals("+15551234", events[0].payload["address"])
		assertEquals("inbox", events[0].payload["direction"])
		assertEquals("sent", events[1].payload["direction"])
		assertTrue(events.first().eventHash.length == 64)
	}

	@Test
	fun `backfill marks collector PAUSED_PERMISSION when SecurityException is thrown`() = runTest {
		ShadowContentResolver.registerProviderInternal(
			Telephony.Sms.CONTENT_URI.authority!!,
			ThrowingSmsProvider(),
			false,
		)

		val events = runCatching { collector.backfill().toList() }.getOrDefault(emptyList())
		assertEquals(emptyList(), events)
		assertEquals(CollectorState.PAUSED_PERMISSION, collector.state)
	}
}

private class TestSmsProvider(private val cursor: Cursor) : android.content.ContentProvider() {
	override fun onCreate() = true
	override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor = cursor
	override fun getType(uri: Uri): String? = null
	override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
	override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
	override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}

private class ThrowingSmsProvider : android.content.ContentProvider() {
	override fun onCreate() = true
	override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
		throw SecurityException("permission denied")
	override fun getType(uri: Uri): String? = null
	override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
	override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
	override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
```

- [ ] **Step 2: Run the test to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.collectors.SmsCollectorTest' -q
```
Expected: FAIL.

- [ ] **Step 3: Write the implementation**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/collectors/SmsCollector.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

class SmsCollector(private val context: Context) : Collector {

	override val source: String = "sms"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				Telephony.Sms.CONTENT_URI,
				PROJECTION,
				null,
				null,
				"${Telephony.Sms.DATE} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(Telephony.Sms._ID)
			val addrCol = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
			val bodyCol = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
			val dateCol = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
			val typeCol = c.getColumnIndexOrThrow(Telephony.Sms.TYPE)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					val address = c.getString(addrCol).orEmpty()
					val body = c.getString(bodyCol).orEmpty()
					val date = c.getLong(dateCol)
					val direction = when (c.getInt(typeCol)) {
						Telephony.Sms.MESSAGE_TYPE_INBOX -> "inbox"
						Telephony.Sms.MESSAGE_TYPE_SENT -> "sent"
						Telephony.Sms.MESSAGE_TYPE_DRAFT -> "draft"
						Telephony.Sms.MESSAGE_TYPE_OUTBOX -> "outbox"
						Telephony.Sms.MESSAGE_TYPE_FAILED -> "failed"
						else -> "other"
					}
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = date,
							payload = mapOf(
								"id" to id,
								"address" to address,
								"body" to body,
								"direction" to direction,
							),
						)
					)
				}
			}
		}
		state = CollectorState.READY
	}

	override fun observe(): Flow<RawEvent> = callbackFlow {
		var lastSeenId = 0L
		val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
			override fun onChange(selfChange: Boolean) {
				val cursor = try {
					context.contentResolver.query(
						Telephony.Sms.CONTENT_URI,
						PROJECTION,
						"${Telephony.Sms._ID} > ?",
						arrayOf(lastSeenId.toString()),
						"${Telephony.Sms._ID} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(Telephony.Sms._ID)
					val addrCol = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
					val bodyCol = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
					val dateCol = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
					val typeCol = c.getColumnIndexOrThrow(Telephony.Sms.TYPE)
					while (c.moveToNext()) {
						val id = c.getLong(idCol)
						lastSeenId = maxOf(lastSeenId, id)
						runCatching {
							trySend(
								RawEvent(
									source = source,
									naturalId = id.toString(),
									capturedAtEpochMs = c.getLong(dateCol),
									payload = mapOf(
										"id" to id.toString(),
										"address" to c.getString(addrCol).orEmpty(),
										"body" to c.getString(bodyCol).orEmpty(),
										"direction" to (when (c.getInt(typeCol)) {
											Telephony.Sms.MESSAGE_TYPE_INBOX -> "inbox"
											Telephony.Sms.MESSAGE_TYPE_SENT -> "sent"
											else -> "other"
										}),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	companion object {
		private val PROJECTION = arrayOf(
			Telephony.Sms._ID,
			Telephony.Sms.ADDRESS,
			Telephony.Sms.BODY,
			Telephony.Sms.DATE,
			Telephony.Sms.TYPE,
		)
	}
}
```

- [ ] **Step 4: Run the test**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.collectors.SmsCollectorTest' -q
```
Expected: PASS (2 tests).

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/collectors/SmsCollector.kt \
        Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/collectors/SmsCollectorTest.kt
git commit -m "phonedata(app): add SmsCollector with backfill + observe + permission-pause"
```

---

# Task 13: Phone — `PairingStore` (DataStore wrapper for token + host)

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/pairing/PairingStore.kt`

- [ ] **Step 1: Create the store**

For Phase 1 we use `EncryptedSharedPreferences` (already in the dependency tree via `androidx.security.crypto`) rather than adding a new proto file — keeps the schema flexible while we iterate.

```kotlin
package com.google.ai.edge.gallery.phonedata.pairing

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class PairingState(
	val host: String?,
	val port: Int,
	val token: String?,
	val deviceId: String?,
) {
	val isPaired: Boolean get() = !host.isNullOrBlank() && !token.isNullOrBlank()
}

class PairingStore(context: Context) {

	private val prefs = EncryptedSharedPreferences.create(
		context,
		"phonedata_pairing",
		MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
		EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
		EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
	)

	fun read(): PairingState = PairingState(
		host = prefs.getString(KEY_HOST, null),
		port = prefs.getInt(KEY_PORT, 8080),
		token = prefs.getString(KEY_TOKEN, null),
		deviceId = prefs.getString(KEY_DEVICE_ID, null),
	)

	fun save(host: String, port: Int, token: String, deviceId: String) {
		prefs.edit()
			.putString(KEY_HOST, host)
			.putInt(KEY_PORT, port)
			.putString(KEY_TOKEN, token)
			.putString(KEY_DEVICE_ID, deviceId)
			.apply()
	}

	fun clear() {
		prefs.edit().clear().apply()
	}

	private companion object {
		const val KEY_HOST = "host"
		const val KEY_PORT = "port"
		const val KEY_TOKEN = "token"
		const val KEY_DEVICE_ID = "device_id"
	}
}
```

- [ ] **Step 2: Verify it compiles**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/pairing/PairingStore.kt
git commit -m "phonedata(app): add encrypted PairingStore for desktop host + bearer token"
```

---

# Task 14: Phone — `PhoneDataSyncClient` (Ktor client wrapper)

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClient.kt`
- Test: `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClientTest.kt`

- [ ] **Step 1: Write the failing test using `MockEngine`**

Create `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClientTest.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneDataSyncClientTest {

	private val pairing = PairingState("desk.tailnet.ts.net", 8080, "tok", "dev1")

	@Test
	fun `postBatch sends events with bearer token and parses ack`() = runTest {
		var receivedAuth: String? = null
		var receivedDeviceId: String? = null
		val engine = MockEngine { req ->
			receivedAuth = req.headers[HttpHeaders.Authorization]
			receivedDeviceId = req.headers["X-Lumen-Device-Id"]
			respond(
				content = ByteReadChannel("""{"accepted":2,"duplicates":0,"rejected":[]}"""),
				status = HttpStatusCode.OK,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val client = PhoneDataSyncClient(buildKtor(engine))

		val ack = client.postBatch(
			pairing,
			batch = SyncBatch(
				events = listOf(
					WireEvent("id1", "sms", "h1", 1, mapOf("body" to "hi")),
					WireEvent("id2", "sms", "h2", 2, mapOf("body" to "yo")),
				),
			),
		)
		assertEquals(2, ack.accepted)
		assertEquals(0, ack.duplicates)
		assertEquals("Bearer tok", receivedAuth)
		assertEquals("dev1", receivedDeviceId)
	}

	@Test
	fun `fetchStatus returns parsed status`() = runTest {
		val engine = MockEngine { _ ->
			respond(
				content = ByteReadChannel("""{"sources":[{"source":"sms","count":3,"lastCapturedAtEpochMs":100,"lastIngestedAtEpochMs":200}]}"""),
				status = HttpStatusCode.OK,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val client = PhoneDataSyncClient(buildKtor(engine))

		val status = client.fetchStatus(pairing)
		assertEquals(1, status.sources.size)
		assertEquals(3, status.sources.first().count)
	}

	@Test
	fun `postBatch throws on 401`() = runTest {
		val engine = MockEngine { _ ->
			respond(
				content = ByteReadChannel("""{"error":"unauthorized"}"""),
				status = HttpStatusCode.Unauthorized,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val client = PhoneDataSyncClient(buildKtor(engine))
		val result = runCatching { client.postBatch(pairing, SyncBatch(emptyList())) }
		assertTrue(result.isFailure)
	}

	private fun buildKtor(engine: MockEngine) = HttpClient(engine) {
		install(ContentNegotiation) { json() }
	}
}
```

- [ ] **Step 2: Run to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClientTest' -q
```
Expected: FAIL.

- [ ] **Step 3: Write the implementation**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClient.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class WireEvent(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val payload: Map<String, String>,
)

@Serializable
data class SyncBatch(val events: List<WireEvent>)

@Serializable
data class SyncBatchAck(
	val accepted: Int,
	val duplicates: Int,
	val rejected: List<SyncRejection> = emptyList(),
)

@Serializable
data class SyncRejection(val eventHash: String, val reason: String)

@Serializable
data class SyncSourceStatus(
	val source: String,
	val count: Long,
	val lastCapturedAtEpochMs: Long?,
	val lastIngestedAtEpochMs: Long?,
)

@Serializable
data class SyncStatusResponse(val sources: List<SyncSourceStatus>)

class SyncException(message: String, val status: HttpStatusCode? = null) : RuntimeException(message)

class PhoneDataSyncClient(private val http: HttpClient) {

	suspend fun postBatch(pairing: PairingState, batch: SyncBatch): SyncBatchAck {
		require(pairing.isPaired) { "Not paired" }
		val resp: HttpResponse = http.post(eventsUrl(pairing)) {
			headers {
				append(HttpHeaders.Authorization, "Bearer ${pairing.token}")
				append("X-Lumen-Device-Id", pairing.deviceId.orEmpty())
			}
			contentType(ContentType.Application.Json)
			setBody(batch)
		}
		if (!resp.status.isSuccess()) throw SyncException("postBatch failed: ${resp.status}", resp.status)
		return resp.body()
	}

	suspend fun fetchStatus(pairing: PairingState): SyncStatusResponse {
		require(pairing.isPaired) { "Not paired" }
		val resp: HttpResponse = http.get(statusUrl(pairing)) {
			headers { append(HttpHeaders.Authorization, "Bearer ${pairing.token}") }
		}
		if (!resp.status.isSuccess()) throw SyncException("fetchStatus failed: ${resp.status}", resp.status)
		return resp.body()
	}

	private fun eventsUrl(p: PairingState) = "http://${p.host}:${p.port}/api/phone/events"
	private fun statusUrl(p: PairingState) = "http://${p.host}:${p.port}/api/phone/status"
}

private fun HttpStatusCode.isSuccess(): Boolean = value in 200..299
```

- [ ] **Step 4: Run the test**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClientTest' -q
```
Expected: PASS (3 tests).

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClient.kt \
        Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClientTest.kt
git commit -m "phonedata(app): add PhoneDataSyncClient (Ktor) with bearer auth + batch + status"
```

---

# Task 15: Phone — `TailscaleDiscovery`

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/discovery/TailscaleDiscovery.kt`
- Test: `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/discovery/TailscaleDiscoveryTest.kt`

- [ ] **Step 1: Write the failing test**

Create the test file:

```kotlin
package com.google.ai.edge.gallery.phonedata.discovery

import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TailscaleDiscoveryTest {

	@Test
	fun `resolve uses cached host when probe succeeds`() = runTest {
		val cached = "desk.tailnet.ts.net"
		val probe = ProbeStub(reachable = setOf(cached))
		val discovery = TailscaleDiscovery(
			cachedHostProvider = { cached },
			cacheWriter = { },
			candidateProvider = { listOf("a", "b", "c") },
			probe = probe,
		)
		assertEquals(cached, discovery.resolve(8080))
	}

	@Test
	fun `resolve falls through candidates when cache fails`() = runTest {
		var savedHost: String? = null
		val probe = ProbeStub(reachable = setOf("c"))
		val discovery = TailscaleDiscovery(
			cachedHostProvider = { "stale.host" },
			cacheWriter = { savedHost = it },
			candidateProvider = { listOf("a", "b", "c") },
			probe = probe,
		)
		assertEquals("c", discovery.resolve(8080))
		assertEquals("c", savedHost)
	}

	@Test
	fun `resolve returns null when nothing is reachable`() = runTest {
		val probe = ProbeStub(reachable = emptySet())
		val discovery = TailscaleDiscovery(
			cachedHostProvider = { null },
			cacheWriter = { },
			candidateProvider = { listOf("a", "b") },
			probe = probe,
		)
		assertNull(discovery.resolve(8080))
	}

	private class ProbeStub(private val reachable: Set<String>) : TailscaleDiscovery.Probe {
		override suspend fun reachable(host: String, port: Int): Boolean = host in reachable
	}
}
```

- [ ] **Step 2: Run to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.discovery.TailscaleDiscoveryTest' -q
```
Expected: FAIL.

- [ ] **Step 3: Write the implementation**

```kotlin
package com.google.ai.edge.gallery.phonedata.discovery

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket

class TailscaleDiscovery(
	private val cachedHostProvider: () -> String?,
	private val cacheWriter: (String) -> Unit,
	private val candidateProvider: () -> List<String>,
	private val probe: Probe = TcpProbe(),
) {
	interface Probe {
		suspend fun reachable(host: String, port: Int): Boolean
	}

	suspend fun resolve(port: Int): String? {
		cachedHostProvider()?.let { cached ->
			if (probe.reachable(cached, port)) return cached
		}
		for (candidate in candidateProvider()) {
			if (probe.reachable(candidate, port)) {
				cacheWriter(candidate)
				return candidate
			}
		}
		return null
	}
}

class TcpProbe(private val timeoutMs: Long = 1_000) : TailscaleDiscovery.Probe {
	override suspend fun reachable(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
		withTimeoutOrNull(timeoutMs) {
			runCatching {
				Socket().use { socket ->
					socket.connect(InetSocketAddress(host, port), timeoutMs.toInt())
					socket.isConnected
				}
			}.getOrDefault(false)
		} ?: false
	}
}
```

The two pluggable seams here are `candidateProvider` (which the production wiring fills with the user-supplied MagicDNS hostname plus, optionally, hostnames read from `/Library/Tailscale/tailscaled.sock`-style local Tailscale APIs — for v1 just the configured hostname plus a configurable second-choice IP) and `cachedHostProvider` / `cacheWriter` (which the production wiring backs with `PairingStore`).

- [ ] **Step 4: Run the test**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.discovery.TailscaleDiscoveryTest' -q
```
Expected: PASS (3 tests).

- [ ] **Step 5: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/discovery/TailscaleDiscovery.kt \
        Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/discovery/TailscaleDiscoveryTest.kt
git commit -m "phonedata(app): add TailscaleDiscovery with cached-host fallthrough and TCP probe"
```

---

# Task 16: Phone — `NetworkModeController`

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/NetworkModeController.kt`

- [ ] **Step 1: Create the controller**

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkMode { OFFLINE, CELLULAR, WIFI }

class NetworkModeController(context: Context) {

	private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
	private val _mode = MutableStateFlow(currentMode())
	val mode: StateFlow<NetworkMode> = _mode.asStateFlow()

	private val callback = object : ConnectivityManager.NetworkCallback() {
		override fun onAvailable(network: Network) { _mode.value = currentMode() }
		override fun onLost(network: Network) { _mode.value = currentMode() }
		override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
			_mode.value = currentMode()
		}
	}

	fun start() {
		cm.registerNetworkCallback(
			NetworkRequest.Builder()
				.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
				.build(),
			callback,
		)
	}

	fun stop() {
		runCatching { cm.unregisterNetworkCallback(callback) }
	}

	private fun currentMode(): NetworkMode {
		val active = cm.activeNetwork ?: return NetworkMode.OFFLINE
		val caps = cm.getNetworkCapabilities(active) ?: return NetworkMode.OFFLINE
		return when {
			caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkMode.WIFI
			caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkMode.CELLULAR
			else -> NetworkMode.OFFLINE
		}
	}
}
```

- [ ] **Step 2: Compile**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/NetworkModeController.kt
git commit -m "phonedata(app): add NetworkModeController exposing WIFI/CELLULAR/OFFLINE flow"
```

---

# Task 17: Phone — `SyncEngine` orchestrator

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/SyncEngine.kt`
- Test: `Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/sync/SyncEngineTest.kt`

- [ ] **Step 1: Write the failing test**

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncEngineTest {

	@Test
	fun `flushOnce sends pending events and deletes acked rows`() = runTest {
		val dao = FakeDao().apply {
			rows += pending("h1", "sms", 1)
			rows += pending("h2", "sms", 2)
		}
		val client = FakeClient(ack = SyncBatchAck(accepted = 2, duplicates = 0))
		val engine = SyncEngine(dao, client, pairingProvider = { PAIRED })

		val result = engine.flushOnce(batchSize = 100)

		assertEquals(2, result.acked)
		assertEquals(0, dao.rows.size)
		assertEquals(1, client.calls.size)
		assertEquals(2, client.calls.first().events.size)
	}

	@Test
	fun `flushOnce keeps rows when client throws`() = runTest {
		val dao = FakeDao().apply {
			rows += pending("h1", "sms", 1)
		}
		val client = FakeClient(throwOnPost = true)
		val engine = SyncEngine(dao, client, pairingProvider = { PAIRED })
		val result = engine.flushOnce(batchSize = 100)
		assertEquals(0, result.acked)
		assertTrue(result.error != null)
		assertEquals(1, dao.rows.size)
	}

	@Test
	fun `flushOnce no-ops when not paired`() = runTest {
		val dao = FakeDao().apply { rows += pending("h1", "sms", 1) }
		val client = FakeClient(ack = SyncBatchAck(0, 0))
		val engine = SyncEngine(dao, client, pairingProvider = { UNPAIRED })
		val result = engine.flushOnce(batchSize = 100)
		assertEquals(0, result.acked)
		assertEquals(1, dao.rows.size)
		assertEquals(0, client.calls.size)
	}

	private fun pending(hash: String, source: String, ts: Long) = PendingEventEntity(
		id = java.util.UUID.randomUUID().toString(),
		source = source,
		eventHash = hash,
		capturedAtEpochMs = ts,
		payloadJson = """{"body":"x"}""",
		attempts = 0,
		lastError = null,
	)

	private companion object {
		val PAIRED = PairingState("desk.ts.net", 8080, "tok", "dev1")
		val UNPAIRED = PairingState(null, 8080, null, null)
	}
}

private class FakeDao : PendingEventDao {
	val rows = mutableListOf<PendingEventEntity>()
	override suspend fun insertIgnore(event: PendingEventEntity) {
		if (rows.none { it.eventHash == event.eventHash }) rows += event
	}
	override suspend fun insertIgnoreAll(events: List<PendingEventEntity>) {
		events.forEach { insertIgnore(it) }
	}
	override suspend fun peek(limit: Int): List<PendingEventEntity> =
		rows.sortedBy { it.capturedAtEpochMs }.take(limit)
	override suspend fun deleteByIds(ids: List<String>) { rows.removeAll { it.id in ids } }
	override suspend fun pendingCount(): Int = rows.size
	override fun pendingCountFlow(): Flow<Int> = flowOf(rows.size)
}

private class FakeClient(
	private val ack: SyncBatchAck = SyncBatchAck(0, 0),
	private val throwOnPost: Boolean = false,
) : PhoneDataSyncClientLike {
	val calls = mutableListOf<SyncBatch>()
	override suspend fun postBatch(pairing: PairingState, batch: SyncBatch): SyncBatchAck {
		if (throwOnPost) throw SyncException("boom")
		calls += batch
		return ack
	}
	override suspend fun fetchStatus(pairing: PairingState) = SyncStatusResponse(emptyList())
}
```

- [ ] **Step 2: Run to verify it fails**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.sync.SyncEngineTest' -q
```
Expected: FAIL.

- [ ] **Step 3: Add the `PhoneDataSyncClientLike` seam**

The test references a `PhoneDataSyncClientLike` interface so the engine doesn't depend on the concrete Ktor wrapper. Add to the bottom of `PhoneDataSyncClient.kt` (the file from Task 14):

```kotlin
interface PhoneDataSyncClientLike {
	suspend fun postBatch(pairing: PairingState, batch: SyncBatch): SyncBatchAck
	suspend fun fetchStatus(pairing: PairingState): SyncStatusResponse
}
```

And make the existing class implement it:

```kotlin
class PhoneDataSyncClient(private val http: HttpClient) : PhoneDataSyncClientLike {
```

- [ ] **Step 4: Write the SyncEngine implementation**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/SyncEngine.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import kotlinx.serialization.json.Json

data class FlushResult(val acked: Int, val pending: Int, val error: Throwable?)

class SyncEngine(
	private val dao: PendingEventDao,
	private val client: PhoneDataSyncClientLike,
	private val pairingProvider: () -> PairingState,
) {
	private val json = Json { ignoreUnknownKeys = true }

	suspend fun flushOnce(batchSize: Int): FlushResult {
		val pairing = pairingProvider()
		if (!pairing.isPaired) {
			return FlushResult(acked = 0, pending = dao.pendingCount(), error = null)
		}
		val rows = dao.peek(batchSize)
		if (rows.isEmpty()) return FlushResult(acked = 0, pending = 0, error = null)

		val batch = SyncBatch(
			events = rows.map { it.toWire() },
		)
		return try {
			val ack = client.postBatch(pairing, batch)
			val ackedIds = rows.map { it.id }
			dao.deleteByIds(ackedIds)
			FlushResult(acked = ack.accepted + ack.duplicates, pending = dao.pendingCount(), error = null)
		} catch (t: Throwable) {
			FlushResult(acked = 0, pending = dao.pendingCount(), error = t)
		}
	}

	private fun PendingEventEntity.toWire(): WireEvent = WireEvent(
		id = id,
		source = source,
		eventHash = eventHash,
		capturedAtEpochMs = capturedAtEpochMs,
		payload = json.decodeFromString<Map<String, String>>(payloadJson),
	)
}
```

- [ ] **Step 5: Run the test**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest --tests 'com.google.ai.edge.gallery.phonedata.sync.SyncEngineTest' -q
```
Expected: PASS (3 tests).

- [ ] **Step 6: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/SyncEngine.kt \
        Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataSyncClient.kt \
        Android/src/app/src/test/java/com/google/ai/edge/gallery/phonedata/sync/SyncEngineTest.kt
git commit -m "phonedata(app): add SyncEngine orchestrator + PhoneDataSyncClientLike seam"
```

---

# Task 18: Phone — `PhoneDataPeriodicWorker` (cellular path)

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataPeriodicWorker.kt`

- [ ] **Step 1: Create the worker**

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

class PhoneDataPeriodicWorker(
	context: Context,
	params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

	private val syncEngine: SyncEngine by inject()

	override suspend fun doWork(): Result {
		val result = syncEngine.flushOnce(batchSize = 500)
		return if (result.error == null) Result.success() else Result.retry()
	}

	companion object {
		const val UNIQUE_NAME = "phonedata-periodic-sync"

		fun schedule(context: Context) {
			val request = PeriodicWorkRequestBuilder<PhoneDataPeriodicWorker>(15, TimeUnit.MINUTES)
				.setConstraints(
					Constraints.Builder()
						.setRequiredNetworkType(NetworkType.CONNECTED)
						.build()
				)
				.build()
			WorkManager.getInstance(context)
				.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
		}

		fun cancel(context: Context) {
			WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
		}
	}
}
```

- [ ] **Step 2: Compile**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataPeriodicWorker.kt
git commit -m "phonedata(app): add PhoneDataPeriodicWorker (15 min cellular drain)"
```

---

# Task 19: Phone — `BackfillWorker` (one-time historical pull per source)

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/BackfillWorker.kt`

- [ ] **Step 1: Create the worker**

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID

private const val KEY_SOURCE = "source"

class BackfillWorker(
	context: Context,
	params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

	private val collectors: Set<Collector> by inject()
	private val dao: PendingEventDao by inject()
	private val json = Json { encodeDefaults = true }

	override suspend fun doWork(): Result {
		val source = inputData.getString(KEY_SOURCE) ?: return Result.failure()
		val collector = collectors.firstOrNull { it.source == source } ?: return Result.failure()

		var enqueued = 0
		try {
			collector.backfill().collect { raw ->
				dao.insertIgnore(
					PendingEventEntity(
						id = UUID.randomUUID().toString(),
						source = raw.source,
						eventHash = raw.eventHash,
						capturedAtEpochMs = raw.capturedAtEpochMs,
						payloadJson = json.encodeToString(raw.payload),
						attempts = 0,
						lastError = null,
					)
				)
				enqueued++
			}
		} catch (t: Throwable) {
			return Result.failure(workDataOf("error" to t.message, "enqueued" to enqueued))
		}
		return Result.success(workDataOf("enqueued" to enqueued))
	}

	companion object {
		fun enqueue(context: Context, source: String) {
			val request = OneTimeWorkRequestBuilder<BackfillWorker>()
				.setInputData(workDataOf(KEY_SOURCE to source))
				.build()
			WorkManager.getInstance(context)
				.enqueueUniqueWork("phonedata-backfill-$source", androidx.work.ExistingWorkPolicy.REPLACE, request)
		}
	}
}
```

- [ ] **Step 2: Compile**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/BackfillWorker.kt
git commit -m "phonedata(app): add BackfillWorker that drains a Collector.backfill() into the outbox"
```

---

# Task 20: Phone — `PhoneDataForegroundService` (Wi-Fi real-time path)

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataForegroundService.kt`

- [ ] **Step 1: Create the service**

```kotlin
package com.google.ai.edge.gallery.phonedata.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.android.ext.android.inject
import java.util.UUID

private const val CHANNEL_ID = "phonedata_sync"
private const val NOTIF_ID = 4711

class PhoneDataForegroundService : Service() {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val collectors: Set<Collector> by inject()
	private val dao: PendingEventDao by inject()
	private val syncEngine: SyncEngine by inject()
	private val json = Json { encodeDefaults = true }

	override fun onBind(intent: Intent?): IBinder? = null

	override fun onCreate() {
		super.onCreate()
		startForeground(NOTIF_ID, buildNotification())
		scope.launch { observeAndPersist() }
		scope.launch { debounceFlush() }
	}

	override fun onDestroy() {
		scope.cancel()
		super.onDestroy()
	}

	private suspend fun observeAndPersist() {
		val merged = collectors.map { it.observe() }.merge()
		merged.collect { raw ->
			dao.insertIgnore(
				PendingEventEntity(
					id = UUID.randomUUID().toString(),
					source = raw.source,
					eventHash = raw.eventHash,
					capturedAtEpochMs = raw.capturedAtEpochMs,
					payloadJson = json.encodeToString(raw.payload),
					attempts = 0,
					lastError = null,
				)
			)
		}
	}

	private suspend fun debounceFlush() {
		while (scope.isActive) {
			delay(250)
			if (dao.pendingCount() > 0) {
				syncEngine.flushOnce(batchSize = 500)
			}
		}
	}

	private fun buildNotification(): Notification {
		val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
		nm.createNotificationChannel(
			NotificationChannel(CHANNEL_ID, "Phone Data Sync", NotificationManager.IMPORTANCE_MIN).apply {
				description = "Streams phone data to your Lumen desktop in real time."
			}
		)
		return NotificationCompat.Builder(this, CHANNEL_ID)
			.setContentTitle("Lumen — Phone Data Sync")
			.setContentText("Streaming events to desktop")
			.setSmallIcon(R.mipmap.ic_launcher)
			.setOngoing(true)
			.setPriority(NotificationCompat.PRIORITY_MIN)
			.build()
	}

	companion object {
		fun start(context: Context) {
			context.startForegroundService(Intent(context, PhoneDataForegroundService::class.java))
		}
		fun stop(context: Context) {
			context.stopService(Intent(context, PhoneDataForegroundService::class.java))
		}
	}
}
```

- [ ] **Step 2: Compile**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataForegroundService.kt
git commit -m "phonedata(app): add PhoneDataForegroundService (Wi-Fi real-time observe + debounced flush)"
```

---

# Task 21: Phone — Manifest updates

**Files:**
- Modify: `Android/src/app/src/main/AndroidManifest.xml`

- [ ] **Step 1: Add SMS permissions and the service**

In `AndroidManifest.xml`, after the existing `<uses-permission>` lines and before `<application>`, add:

```xml
    <uses-permission android:name="android.permission.READ_SMS" />
    <uses-permission android:name="android.permission.RECEIVE_SMS" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
```

Inside the `<application>` block, add:

```xml
        <service
            android:name="com.google.ai.edge.gallery.phonedata.sync.PhoneDataForegroundService"
            android:foregroundServiceType="dataSync"
            android:exported="false" />
```

(Phase 2 will add the rest of the permissions and the NotificationListenerService.)

- [ ] **Step 2: Verify the manifest still parses**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:processDebugManifest -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/AndroidManifest.xml
git commit -m "phonedata(app): manifest — READ_SMS, RECEIVE_SMS, FOREGROUND_SERVICE_DATA_SYNC, register sync service"
```

---

# Task 22: Phone — `PhoneDataViewModel` and `PhoneDataScreen`

**Files:**
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/ui/PhoneDataViewModel.kt`
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/ui/PhoneDataScreen.kt`
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/ui/PhoneDataRoute.kt`
- Modify: `Android/src/app/src/main/res/values/strings.xml`

- [ ] **Step 1: Add the strings**

In `Android/src/app/src/main/res/values/strings.xml`, add inside `<resources>`:

```xml
    <string name="drawer_phonedata_label">Phone Data</string>
    <string name="drawer_phonedata_description">Stream your phone activity into Lumen</string>
    <string name="phonedata_title">Phone Data</string>
    <string name="phonedata_pair_button">Pair with desktop</string>
    <string name="phonedata_sync_now">Sync now</string>
    <string name="phonedata_grant_permissions">Grant permissions</string>
    <string name="phonedata_backfill_history">Backfill history</string>
    <string name="phonedata_offline">Offline — desktop unreachable</string>
    <string name="phonedata_pending_format">%1$d pending</string>
```

- [ ] **Step 2: Create the ViewModel**

```kotlin
package com.google.ai.edge.gallery.phonedata.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import com.google.ai.edge.gallery.phonedata.sync.BackfillWorker
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataForegroundService
import com.google.ai.edge.gallery.phonedata.sync.SyncEngine
import com.google.ai.edge.gallery.phonedata.sync.SyncSourceStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SourceRow(
	val source: String,
	val label: String,
	val collectorState: CollectorState,
	val permissionGranted: Boolean,
	val pendingLocal: Int,
	val totalRemote: Long?,
	val lastIngestedEpochMs: Long?,
)

data class PhoneDataUiState(
	val pairing: PairingState,
	val rows: List<SourceRow>,
	val recentEvents: List<PendingEventEntity>,
	val statusError: String?,
)

class PhoneDataViewModel(
	app: Application,
	private val pairingStore: PairingStore,
	private val collectors: Set<Collector>,
	private val dao: PendingEventDao,
	private val syncEngine: SyncEngine,
) : AndroidViewModel(app) {

	private val _state = MutableStateFlow(initialState())
	val state: StateFlow<PhoneDataUiState> = _state.asStateFlow()

	init {
		refresh()
	}

	fun refresh() {
		viewModelScope.launch {
			val pairing = pairingStore.read()
			val pending = dao.peek(100)
			val statusByName: Map<String, SyncSourceStatus> = if (pairing.isPaired) {
				runCatching { syncEngine.fetchStatusOrEmpty(pairing) }.getOrDefault(emptyMap())
			} else emptyMap()
			val rows = collectors.map { c ->
				SourceRow(
					source = c.source,
					label = c.source.replaceFirstChar { it.uppercase() },
					collectorState = c.state,
					permissionGranted = isPermissionGranted(c.source),
					pendingLocal = pending.count { it.source == c.source },
					totalRemote = statusByName[c.source]?.count,
					lastIngestedEpochMs = statusByName[c.source]?.lastIngestedAtEpochMs,
				)
			}
			_state.value = PhoneDataUiState(
				pairing = pairing,
				rows = rows,
				recentEvents = pending,
				statusError = null,
			)
		}
	}

	fun syncNow() {
		viewModelScope.launch {
			syncEngine.flushOnce(batchSize = 500)
			refresh()
		}
	}

	fun startForegroundService() {
		PhoneDataForegroundService.start(getApplication())
	}

	fun backfill(source: String) {
		BackfillWorker.enqueue(getApplication(), source)
	}

	fun savePairing(host: String, port: Int, token: String, deviceId: String) {
		pairingStore.save(host, port, token, deviceId)
		refresh()
	}

	private fun initialState() = PhoneDataUiState(
		pairing = pairingStore.read(),
		rows = emptyList(),
		recentEvents = emptyList(),
		statusError = null,
	)

	private fun isPermissionGranted(source: String): Boolean {
		val perm = when (source) {
			"sms" -> android.Manifest.permission.READ_SMS
			else -> return false
		}
		return ContextCompat.checkSelfPermission(getApplication(), perm) == PackageManager.PERMISSION_GRANTED
	}
}

private suspend fun SyncEngine.fetchStatusOrEmpty(pairing: PairingState): Map<String, SyncSourceStatus> {
	// Defer to the client through the engine — we'll add this method in a small follow-up if needed.
	// For Phase 1 this returns empty; the screen still functions.
	return emptyMap()
}
```

(Note: the engine is fine without `fetchStatusOrEmpty` for Phase 1 — the function is a placeholder that returns empty until the screen needs remote totals. Adding it as a real method through the engine is a 5-line follow-up but not required to ship Phase 1.)

- [ ] **Step 3: Create the Compose screen**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/ui/PhoneDataScreen.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.R
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneDataScreen(
	onBack: () -> Unit,
	viewModel: PhoneDataViewModel = koinViewModel(),
) {
	val state by viewModel.state.collectAsState()

	val smsPermission = rememberLauncherForActivityResult(
		ActivityResultContracts.RequestPermission()
	) { granted -> if (granted) viewModel.refresh() }

	Scaffold(
		topBar = {
			TopAppBar(title = { Text(stringResource(R.string.phonedata_title)) })
		},
	) { padding ->
		Column(
			modifier = Modifier
				.fillMaxSize()
				.padding(padding)
				.padding(16.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {

			if (!state.pairing.isPaired) {
				PairingCard(onPair = { host, port, token, deviceId ->
					viewModel.savePairing(host, port, token, deviceId)
				})
			} else {
				Text("Paired with ${state.pairing.host}", style = MaterialTheme.typography.bodyMedium)
			}

			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Button(onClick = { viewModel.syncNow() }) { Text(stringResource(R.string.phonedata_sync_now)) }
				Button(onClick = { viewModel.startForegroundService() }) { Text("Start service") }
			}

			Text("Sources", style = MaterialTheme.typography.titleMedium)
			LazyColumn(
				modifier = Modifier.fillMaxWidth().height(280.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(state.rows) { row ->
					SourceCard(
						row = row,
						onGrant = {
							if (row.source == "sms") smsPermission.launch(android.Manifest.permission.READ_SMS)
						},
						onBackfill = { viewModel.backfill(row.source) },
					)
				}
			}

			Spacer(Modifier.height(8.dp))

			Text("Recent events (local outbox)", style = MaterialTheme.typography.titleMedium)
			LazyColumn(
				modifier = Modifier.fillMaxWidth().fillMaxSize(),
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				items(state.recentEvents) { e ->
					Card(shape = RoundedCornerShape(8.dp)) {
						Column(modifier = Modifier.padding(8.dp)) {
							Text("${e.source} · ${e.eventHash.take(8)}", style = MaterialTheme.typography.labelSmall)
							Text(e.payloadJson, style = MaterialTheme.typography.bodySmall, maxLines = 2)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun SourceCard(
	row: SourceRow,
	onGrant: () -> Unit,
	onBackfill: () -> Unit,
) {
	Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
		Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
			Text(row.label, style = MaterialTheme.typography.titleSmall)
			Text(
				if (row.permissionGranted) "Permission granted · ${row.collectorState}"
				else "Permission missing",
				style = MaterialTheme.typography.bodySmall,
			)
			Text("${row.pendingLocal} pending · ${row.totalRemote ?: "?"} on desktop")
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				if (!row.permissionGranted) Button(onClick = onGrant) { Text("Grant") }
				if (row.permissionGranted) Button(onClick = onBackfill) { Text("Backfill") }
			}
		}
	}
}

@Composable
private fun PairingCard(onPair: (host: String, port: Int, token: String, deviceId: String) -> Unit) {
	var host by remember { mutableStateOf("") }
	var token by remember { mutableStateOf("") }
	var deviceId by remember { mutableStateOf("fold7") }
	Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
		Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Text("Pair with desktop", style = MaterialTheme.typography.titleSmall)
			OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host (MagicDNS)") }, modifier = Modifier.fillMaxWidth())
			OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Bearer token") }, modifier = Modifier.fillMaxWidth())
			OutlinedTextField(value = deviceId, onValueChange = { deviceId = it }, label = { Text("Device ID") }, modifier = Modifier.fillMaxWidth())
			Button(onClick = { onPair(host.trim(), 8080, token.trim(), deviceId.trim()) }) { Text("Save") }
		}
	}
}
```

The pairing UI in Phase 1 is a manual text-entry form. The QR-based pairing flow is a polish task — the design is correct but it's not on the critical path for proving the pipeline works. Add it after Phase 1 is green.

- [ ] **Step 4: Create the route**

Create `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/ui/PhoneDataRoute.kt`:

```kotlin
package com.google.ai.edge.gallery.phonedata.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

const val PHONE_DATA_ROUTE = "phone_data"

@Composable
fun PhoneDataRoute(navController: NavController) {
	PhoneDataScreen(onBack = { navController.popBackStack() })
}

fun NavGraphBuilder.phoneDataDestination(navController: NavController) {
	composable(PHONE_DATA_ROUTE) {
		PhoneDataRoute(navController)
	}
}
```

- [ ] **Step 5: Compile**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:compileDebugKotlin -q
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/ui/ \
        Android/src/app/src/main/res/values/strings.xml
git commit -m "phonedata(app): add Phone Data screen, ViewModel, route, and string resources"
```

---

# Task 23: Phone — Drawer entry, nav graph, and DI registration

**Files:**
- Modify: `Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt`
- Modify: `Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/navigation/GalleryNavGraph.kt`
- Modify: `Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt`
- Create: `Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/PhoneDataModule.kt`

- [ ] **Step 1: Create a feature-local Koin module**

Putting all phonedata wiring in one file keeps `AppModule.kt` manageable.

```kotlin
package com.google.ai.edge.gallery.phonedata

import android.content.Context
import com.google.ai.edge.gallery.phonedata.collectors.SmsCollector
import com.google.ai.edge.gallery.phonedata.discovery.TailscaleDiscovery
import com.google.ai.edge.gallery.phonedata.outbox.OutboxDatabase
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import com.google.ai.edge.gallery.phonedata.sync.NetworkModeController
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClient
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClientLike
import com.google.ai.edge.gallery.phonedata.sync.SyncEngine
import com.google.ai.edge.gallery.phonedata.ui.PhoneDataViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val phoneDataModule = module {

	single { OutboxDatabase.create(get()) }
	single<PendingEventDao> { get<OutboxDatabase>().pendingEventDao() }

	single { PairingStore(get<Context>()) }

	single(named("phonedataKtor")) {
		HttpClient(CIO) {
			install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
		}
	}
	single<PhoneDataSyncClientLike> { PhoneDataSyncClient(get(named("phonedataKtor"))) }

	single { SmsCollector(get<Context>()) }
	single<Set<Collector>> { setOf(get<SmsCollector>()) }

	single {
		SyncEngine(
			dao = get(),
			client = get(),
			pairingProvider = { get<PairingStore>().read() },
		)
	}

	single { NetworkModeController(get<Context>()) }
	single {
		TailscaleDiscovery(
			cachedHostProvider = { get<PairingStore>().read().host },
			cacheWriter = { /* PairingStore.save handles persistence */ },
			candidateProvider = { listOfNotNull(get<PairingStore>().read().host) },
		)
	}

	viewModel {
		PhoneDataViewModel(
			app = get(),
			pairingStore = get(),
			collectors = get(),
			dao = get(),
			syncEngine = get(),
		)
	}
}
```

- [ ] **Step 2: Hook the new module into Koin startup**

Find where `appModule` is started (likely in `GalleryApplication` or wherever `startKoin` is called). The brainstorming pass showed `AppModule.kt` is the only Koin module, but Koin can register multiple. In `Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt`, append at the bottom of the file (outside the existing module block):

```kotlin
import com.google.ai.edge.gallery.phonedata.phoneDataModule

val allAppModules = listOf(appModule, phoneDataModule)
```

Then find where `appModule` is registered in the application's `startKoin { modules(appModule) }` call (search the codebase: `grep -r "modules(appModule)" Android/src/app`) and replace it with `modules(allAppModules)`.

- [ ] **Step 3: Wire the route into the nav graph**

In `Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/navigation/GalleryNavGraph.kt`, add the import:

```kotlin
import com.google.ai.edge.gallery.phonedata.ui.phoneDataDestination
```

And inside the existing `NavHost(...) { ... }` block, add:

```kotlin
        phoneDataDestination(navController = navController)
```

- [ ] **Step 4: Add the drawer card**

In `HomeScreen.kt`, find the existing `Row` with the Settings + Models drawer items (around line 286–327). Add a second `Row` immediately after that one, still inside the surrounding `Column`:

```kotlin
              Spacer(modifier = Modifier.height(16.dp))
              Row(modifier = Modifier.fillMaxWidth()) {
                SquareDrawerItem(
                  label = stringResource(R.string.drawer_phonedata_label),
                  description = stringResource(R.string.drawer_phonedata_description),
                  icon = Icons.Rounded.PhoneAndroid,
                  onClick = {
                    scope.launch { drawerState.close() }
                    scope.launch {
                      delay(50)
                      navController.navigate(com.google.ai.edge.gallery.phonedata.ui.PHONE_DATA_ROUTE)
                    }
                  },
                  modifier = Modifier.weight(1f),
                  iconBrush =
                    linearGradient(
                      colors =
                        listOf(
                          MaterialTheme.customColors.taskBgGradientColors[0][0],
                          MaterialTheme.customColors.taskBgGradientColors[0][1],
                        )
                    ),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Box(modifier = Modifier.weight(1f))
              }
```

Add the imports at the top of `HomeScreen.kt`:

```kotlin
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
```

Note: `HomeScreen` may not currently expose `navController` to the drawer scope. Check the surrounding function signature — if it doesn't, plumb it through (the function lives in the same file). If `HomeScreen` uses a parent-passed navigation callback pattern instead of NavController, follow that pattern (add a new `onPhoneDataClicked: () -> Unit` parameter and wire it from the call site).

- [ ] **Step 5: Compile and run all unit tests**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:assembleDebug :app:testDebugUnitTest -q
```
Expected: BUILD SUCCESSFUL, all unit tests pass.

- [ ] **Step 6: Commit**

```bash
cd "/home/rileyt/Instance ai"
git add Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/PhoneDataModule.kt \
        Android/src/app/src/main/java/com/google/ai/edge/gallery/di/AppModule.kt \
        Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/navigation/GalleryNavGraph.kt \
        Android/src/app/src/main/java/com/google/ai/edge/gallery/ui/home/HomeScreen.kt
git commit -m "phonedata(app): wire PhoneDataModule into Koin, add drawer card and nav route"
```

---

# Task 24: End-to-end manual verification

**No code changes — this is the proof that Phase 1 is shippable.**

- [ ] **Step 1: Bring up the desktop backend**

```
cd "/home/rileyt/Instance ai"
export PHONE_DATA_TOKEN="$(openssl rand -hex 24)"
echo "Token: $PHONE_DATA_TOKEN"
docker compose up -d --build
```

Wait for `lumen-server` to be healthy:

```
curl -s http://localhost:8080/health
```
Expected: `OK`.

- [ ] **Step 2: Confirm the desktop is on the tailnet**

```
tailscale status
```
Note its MagicDNS hostname (something like `desktop.tailnet-name.ts.net`).

- [ ] **Step 3: Build and install the app**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:installDebug
```
Or, if `installDebug` doesn't pick up the connected Fold 7:

```
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- [ ] **Step 4: Pair the phone**

1. Open the Lumen app on the Fold 7.
2. Open the drawer → tap **Phone Data**.
3. Fill in the pairing form: host = your MagicDNS name, token = the value of `$PHONE_DATA_TOKEN` from Step 1, device ID = `fold7`.
4. Tap Save.
5. The screen should show "Paired with `<host>`".

- [ ] **Step 5: Grant SMS permission and start the service**

1. Tap **Grant** on the SMS source row → accept the permission prompt.
2. Tap **Start service** → confirm the persistent low-priority notification appears.

- [ ] **Step 6: Backfill SMS history**

1. Tap **Backfill** on the SMS row.
2. Watch the local pending count rise then drop as the sync engine drains it.
3. On the desktop:

```
docker compose exec postgres psql -U lumen -d lumen \
    -c "SELECT source, count(*), max(captured_at) FROM phone_events GROUP BY source;"
```
Expected: a row for `sms` with a count matching what's on your phone.

- [ ] **Step 7: Send a live test SMS**

Send yourself a new text. Within ~5 seconds (Wi-Fi):

1. The new event should appear in the screen's "Recent events" list.
2. On the desktop:

```
docker compose exec postgres psql -U lumen -d lumen \
    -c "SELECT source, event_hash, captured_at FROM phone_events WHERE source='sms' ORDER BY captured_at DESC LIMIT 1;"
```
3. Within ~30s, check that a memory was extracted:

```
docker compose exec postgres psql -U lumen -d lumen \
    -c "SELECT count(*) FROM memories WHERE source_conversation_id LIKE 'phone:sms:%';"
```

- [ ] **Step 8: Cellular path**

1. Disable Wi-Fi on the phone.
2. Send another test SMS.
3. The pending count should rise to ≥1 immediately.
4. Within 15 minutes, the periodic worker should drain it (verify by re-running the count query). To bypass the wait, force the worker by killing and reopening the app — the screen's "Sync now" button will drain it.

- [ ] **Step 9: Permission revocation**

1. In Android Settings → Apps → Lumen → Permissions, revoke SMS.
2. Reopen the screen. The SMS row should reflect "Permission missing".
3. The app must not crash.

- [ ] **Step 10: Run the full unit test suite**

```
cd "/home/rileyt/Instance ai/Android/src"
./gradlew :app:testDebugUnitTest :server:test
```
Expected: BUILD SUCCESSFUL, all tests pass.

- [ ] **Step 11: Commit nothing — record results**

If all 10 steps pass, Phase 1 is complete. Move on to Phase 2 (per-collector tasks). If any step fails, stop and debug — don't paper over it.

---

## Self-review checklist (run after the agent finishes)

- [ ] All `phone_events` rows from a known SMS sample appear with matching `event_hash` (idempotent re-ingest).
- [ ] No crashes when the desktop is unreachable.
- [ ] No crashes when SMS permission is revoked at runtime.
- [ ] No raw SMS bodies in any logcat / server log line (only hashes and lengths).
- [ ] The foreground service notification shows up and the service is killed cleanly when the app is force-stopped.
- [ ] `:server:test` and `:app:testDebugUnitTest` both pass green.

---

## What's deliberately deferred to Phase 2

- Other collectors: CallLog, Contacts, Notifications, UsageStats, Calendar, PhotosMetadata, Clipboard, Files, Location.
- QR-code-based pairing (Phase 1 uses manual entry).
- `NetworkModeController` actually flipping the foreground service on/off based on Wi-Fi state (Phase 1 starts the service from a button; Phase 2 ties it to the network callback).
- Backfill progress reporting (`X / Y` rows).
- SQLCipher passphrase on the outbox.
- Desktop dashboard UI (Phase 4).
