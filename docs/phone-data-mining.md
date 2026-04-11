# Phone Data Mining

**Status:** Phase 1 + Phase 2 + Phase 3 + Phase 4 complete. Quantified-self dashboard, semantic search, and chat-with-your-data are live on both the Android app ("Phone Explorer" drawer tile) and the Compose Desktop app.
**Last updated:** 2026-04-10
**Owner:** The Lumen Android app on the Galaxy Z Fold 7 (phone side) + `lumen-server` on the desktop (brain).

---

## What this is

The phone continuously captures structured events from ten on-device data sources, buffers them locally in a Room outbox, and streams them over Tailscale to the Lumen desktop server. The server archives every event in Postgres and embeds the text-bearing ones with pgvector so the existing chat / agent pipelines pull phone context through the same `memories` table they already use.

Three goals, one store:

1. **Personal LLM context** — chat and agents can recall "what did I text Alice last Tuesday" because those messages are in `memories`.
2. **Quantified-self dashboard** (future) — per-source timelines, usage stats, and trends read directly from `phone_events`.
3. **Searchable personal archive** — fuzzy search across everything the phone has seen, powered by the same pgvector index.

The phone is a dumb-but-resilient collector. The desktop is the brain.

---

## Architecture

```
┌─────────────────────────── Phone (Lumen Android) ──────────────────────────┐
│                                                                            │
│  Collectors (one per source)                                               │
│    SMS · CallLog · Contacts · Calendar · Photos · Files                    │
│    Notifications · UsageStats · Clipboard · Location                       │
│           │                                                                │
│           │  RawEvent (source, naturalId, capturedAtMs, payload map)       │
│           ▼                                                                │
│  Room outbox (pending_events, INSERT OR IGNORE on eventHash)               │
│           │                                                                │
│           ▼                                                                │
│  SyncEngine ─ network-aware                                                │
│      ├─ Wi-Fi   → PhoneDataForegroundService  (250 ms debounced flush)     │
│      └─ Cell    → PhoneDataPeriodicWorker     (WorkManager, 15 min)        │
│           │                                                                │
│           ▼                                                                │
│  TailscaleDiscovery ─ MagicDNS lookup, cached host                         │
└───────────┼────────────────────────────────────────────────────────────────┘
            │  HTTP over tailnet, bearer auth
            ▼
┌────────── Desktop (lumen-server) ──────────────────────────────────────────┐
│                                                                            │
│  POST /api/phone/events  ─ batch ingest, idempotent on event_hash          │
│  GET  /api/phone/status  ─ per-source counts + last seen                   │
│  GET  /api/pair/qr       ─ QR-encoded pairing payload (unauth, tailnet)    │
│  GET  /api/pair/payload  ─ same payload as plain JSON (debug)              │
│           │                                                                │
│           ▼                                                                │
│  PhoneEventRepository  →  phone_events (source, payload JSONB, ts)         │
│           │                                                                │
│           ▼                                                                │
│  PhoneMemoryEnricher (30 s tick, parallelism=5, drain-hot-tail)            │
│           │                                                                │
│           ▼                                                                │
│  EmbeddingService (Ollama nomic-embed-text, 768-dim)                       │
│           │                                                                │
│           ▼                                                                │
│  memories (existing table + pgvector ivfflat cosine index)                 │
│                                                                            │
│  → chat / agents already query memories; phone data appears automatically  │
└────────────────────────────────────────────────────────────────────────────┘
```

The existing chat / agent flows that already query `memories` via pgvector pick up phone data with no further changes.

---

## Sources

Ten collectors, one file each in [Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/collectors/](../Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/collectors/).

| # | Source | Android API | Permission | Backfill | Observe | Payload keys | Memory-worthy |
|---|---|---|---|---|---|---|---|
| 1 | `sms` | `Telephony.Sms` | `READ_SMS` (runtime) | ✅ | ContentObserver | id, address, body, direction | ✅ |
| 2 | `calllog` | `CallLog.Calls` | `READ_CALL_LOG` (runtime) | ✅ | ContentObserver | id, number, cachedName, durationSec, type | — |
| 3 | `contacts` | `ContactsContract.Contacts` | `READ_CONTACTS` (runtime) | ✅ | ContentObserver | id, displayName, hasPhoneNumber, starred | ✅ |
| 4 | `calendar` | `CalendarContract.Events` | `READ_CALENDAR` (runtime) | ✅ | ContentObserver | id, title, description, location, start/endEpochMs, calendarId, allDay | ✅ |
| 5 | `notification` | `NotificationListenerService` | `BIND_NOTIFICATION_LISTENER_SERVICE` (settings) | — | SharedFlow from listener | key, package, title, text, id, tag | ✅ |
| 6 | `clipboard` | `ClipboardManager` | none (foreground only) | — | `OnPrimaryClipChangedListener` | text, label | ✅ |
| 7 | `usagestats` | `UsageStatsManager.INTERVAL_DAILY` | `PACKAGE_USAGE_STATS` (settings) | ✅ (30 d) | 15 min poll | package, totalTimeMs, first/last/lastUsedMs | — |
| 8 | `photos` | `MediaStore.Images.Media` | `READ_MEDIA_IMAGES` (runtime, API 33+) | ✅ | ContentObserver | id, displayName, mimeType, sizeBytes, width, height, dateTaken/AddedEpochMs | — |
| 9 | `files` | `MediaStore.Files` (document/audio/video) | `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO` + `READ_MEDIA_AUDIO` | ✅ | ContentObserver | id, displayName, mimeType, sizeBytes, mediaType, dateAddedEpochMs | — |
| 10 | `location` | AOSP `LocationManager` (GPS + NETWORK) | `ACCESS_FINE/COARSE_LOCATION` (+ background + `FOREGROUND_SERVICE_LOCATION`) | — | LocationListener (min 60 s / 25 m) | provider, latitude, longitude, accuracyM, altitudeM, speedMps, bearingDeg | — |

### Memory-worthy vs. archive-only

A source is "memory-worthy" when embedding its payload as natural-language text adds retrieval value. The enricher reads [`MEMORY_WORTHY_SOURCES` in `PhoneEventRepository.kt`](../Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEventRepository.kt#L17):

```kotlin
private val MEMORY_WORTHY_SOURCES = setOf("sms", "notification", "calendar", "clipboard", "contacts")
```

The other five (`calllog`, `usagestats`, `photos`, `files`, `location`) land in `phone_events` as structured data — you query them by source/time/package — but are *never* embedded. A lat/long or a file size through a language model just produces noise. The quantified-self dashboard (future work) consumes them directly.

### RawEvent and deduplication

Every collector emits [`RawEvent`](../Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/Collector.kt):

```kotlin
data class RawEvent(
    val source: String,           // "sms", "calllog", …
    val naturalId: String,         // provider-assigned ID or composite
    val capturedAtEpochMs: Long,
    val payload: Map<String, String>,
) {
    val eventHash: String by lazy {
        sha256("$source|$naturalId|$capturedAtEpochMs")
    }
}
```

`eventHash` is the idempotency key all the way through. The Room outbox uses `INSERT OR IGNORE` on it, and the server's `PhoneEvents.eventHash` has a unique index. Re-running a backfill — intentional or accidental — is safe and cheap.

---

## Phone side

### Package layout

```
Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/
├── Collector.kt                   # interface + RawEvent + CollectorState enum
├── PhoneDataModule.kt             # Koin bindings (named("phonedataCollectors"))
├── collectors/
│   ├── SmsCollector.kt
│   ├── CallLogCollector.kt
│   ├── ContactsCollector.kt
│   ├── CalendarCollector.kt
│   ├── NotificationCollector.kt
│   ├── UsageStatsCollector.kt
│   ├── ClipboardCollector.kt
│   ├── PhotosMetadataCollector.kt
│   ├── FilesCollector.kt
│   └── LocationCollector.kt
├── services/
│   └── LumenNotificationListenerService.kt   # + NotificationBus SharedFlow
├── outbox/
│   ├── OutboxDatabase.kt          # Room DB (phonedata_outbox.db)
│   ├── PendingEventDao.kt
│   └── PendingEventEntity.kt
├── sync/
│   ├── SyncEngine.kt              # pure logic (dao + client + pairing provider)
│   ├── NetworkModeController.kt   # ConnectivityManager.NetworkCallback
│   ├── PhoneDataForegroundService.kt  # Wi-Fi path, 250 ms debounce flush loop
│   ├── PhoneDataPeriodicWorker.kt # cellular path, 15 min WorkManager
│   ├── BackfillWorker.kt          # one-shot history dump per source
│   ├── PhoneDataSyncClient.kt     # Ktor client + wire DTOs
├── discovery/
│   └── TailscaleDiscovery.kt      # MagicDNS lookup + cache
├── pairing/
│   └── PairingStore.kt            # EncryptedSharedPreferences wrapper
└── ui/
    ├── PhoneDataScreen.kt         # Compose UI: pairing card, rows, timeline
    ├── PhoneDataViewModel.kt      # permission map, label map, source ordering
    └── PhoneDataRoute.kt          # nav entry
```

### Koin registration — named qualifier required

Koin erases generics on the JVM. Registering `single<Set<Collector>> { … }` collides with `AppModule`'s pre-existing `Set<CustomTask>` binding — the runtime hands the wrong set to whichever consumer asks second, crashing `ModelManagerViewModel` with a `ClassCastException` the first time it queries the allowlist. Fixed with a named qualifier:

```kotlin
// PhoneDataModule.kt
single<Set<Collector>>(named("phonedataCollectors")) {
    setOf(
        get<SmsCollector>(),
        get<CallLogCollector>(),
        get<ContactsCollector>(),
        get<CalendarCollector>(),
        get<PhotosMetadataCollector>(),
        get<FilesCollector>(),
        get<NotificationCollector>(),
        get<UsageStatsCollector>(),
        get<ClipboardCollector>(),
        get<LocationCollector>(),
    )
}
```

Every consumer (`PhoneDataViewModel`, `PhoneDataForegroundService`, `BackfillWorker`) injects with `named("phonedataCollectors")`. If you add a new collector, register it *and* add it to the set — missing the second step means the collector compiles fine and does nothing.

### Sync engine lifecycle

Two paths, only one runs at a time, decided by [`PhoneDataController`](../Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataController.kt) — a process-wide singleton started from `GalleryApplication.onCreate()` that watches the `NetworkModeController.mode` StateFlow and flips the right sync path based on the current transport. It also no-ops entirely when the device is unpaired, so starting it on cold boot is always safe.

**Wi-Fi path — [`PhoneDataForegroundService`](../Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataForegroundService.kt)**

- Starts a persistent notification (`FOREGROUND_SERVICE_DATA_SYNC` type).
- `observeAndPersist` merges `Collector.observe()` flows from every collector and inserts into the outbox.
- `debounceFlush` polls the outbox count every 250 ms; if `> 0`, calls `SyncEngine.flushOnce(batchSize = 500)`.
- Near-real-time end-to-end: a new SMS lands in `phone_events` typically within 1 s.

**Cellular path — [`PhoneDataPeriodicWorker`](../Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/PhoneDataPeriodicWorker.kt)**

- WorkManager, 15-minute periodic cadence, scheduled automatically by `PhoneDataController` when the network mode transitions to `CELLULAR`.
- Expedited job triggered when the outbox crosses 50 pending events.
- Drains in batches of 500.
- Cancelled automatically on `WIFI` or `OFFLINE` — the foreground service handles Wi-Fi, and there is nothing to do offline.

**`SyncEngine.flushOnce`** is pure logic — no service, no worker, no coroutine scope. It takes a DAO, an HTTP client, and a pairing provider; it can be called from anywhere. Errors are returned in `FlushResult.error`, not thrown; the caller decides whether to log or retry. See [`SyncEngine.kt`](../Android/src/app/src/main/java/com/google/ai/edge/gallery/phonedata/sync/SyncEngine.kt).

> **Gotcha:** The original `flushOnce` swallowed exceptions silently, which made debugging Phase 2's "nothing is flowing" symptom invisible. The current version logs the first failure of each exception class (tag `PhoneDataSync`) and clears the dedupe marker on success, so transient failures don't spam logs but a new failure mode is always visible.

### Permission model — three kinds

Not all grants are runtime permissions. `PhoneDataViewModel.runtimePermissionsFor(source)` returns the list the `ActivityResultContracts.RequestMultiplePermissions` launcher should ask for; sources with an empty list go through a settings deep-link instead:

| Source | Grant mechanism |
|---|---|
| `sms`, `calllog`, `contacts`, `calendar`, `photos`, `files`, `location` | Standard runtime permission dialog via `RequestMultiplePermissions` |
| `usagestats` | `Settings.ACTION_USAGE_ACCESS_SETTINGS` deep-link |
| `notification` | `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` deep-link |
| `clipboard` | No grant needed; works only while the foreground service is running (Android 10+ design) |

`PhoneDataScreen.SourceCard.onGrant` dispatches on source type to the right intent or launcher. If a source has neither runtime perms nor a known deep-link, it falls back to the app's own details page.

### Pairing — QR + EncryptedSharedPreferences

On first run, tap **Pair with desktop** → scan the QR the desktop serves at `http://<tailnet-host>:18080/api/pair/qr`. The QR encodes:

```json
{"host": "riley-systemproductname", "port": 18080, "token": "<48-hex-char secret>"}
```

The phone decodes it via Google Play Services' code scanner (`com.google.mlkit.vision.codescanner`), then stores `host/port/token/deviceId` in an `EncryptedSharedPreferences` file at `shared_prefs/phonedata_pairing.xml`. All sync requests include `Authorization: Bearer <token>` and `X-Lumen-Device-Id: <deviceId>`.

The token is generated by the server on first launch (via `PHONE_DATA_TOKEN` env var) and never rotates on its own — if you regenerate it, re-pair. Tailscale ACLs are the second line of defense; don't expose the server to the public internet.

---

## Server side

### Package layout

```
Android/src/server/src/main/kotlin/com/lumen/server/phonedata/
├── PhoneEvents.kt             # Exposed Table (see the ColumnSet.source gotcha below)
├── PhoneEventDto.kt           # @Serializable wire DTOs (no deviceId on wire — header)
├── PhoneEventRepository.kt    # Interface + Postgres impl, MEMORY_WORTHY_SOURCES set
├── PhoneRoutes.kt             # /api/phone/events, /api/phone/status (bearer)
├── PhoneDataPairRoutes.kt     # /api/pair/qr (SVG), /api/pair/payload (JSON, debug)
└── PhoneMemoryEnricher.kt     # 30s tick, parallelism=5, drain-hot-tail, supervisorScope
```

### Schema

[`phone_events`](../Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneEvents.kt):

```
id               varchar(36) PRIMARY KEY
source           varchar(32)                -- column name, see gotcha
event_hash       varchar(64) UNIQUE         -- idempotency key
device_id        varchar(64)
captured_at      timestamp                  -- when it happened on the phone
ingested_at      timestamp                  -- when the server received it
memory_processed boolean  DEFAULT false
memory_attempts  integer  DEFAULT 0
payload          jsonb                      -- all source-specific fields
```

Indexes (created in [`DatabaseFactory.init`](../Android/src/server/src/main/kotlin/com/lumen/server/db/DatabaseFactory.kt)):

```sql
CREATE INDEX phone_events_source_captured_idx
  ON phone_events (source, captured_at DESC);

CREATE INDEX phone_events_memory_unprocessed_idx
  ON phone_events (memory_processed, source)
  WHERE memory_processed = false;
```

The second index is partial — it only contains rows the enricher still cares about, so every tick scans a tiny, bounded set.

> **Gotcha: `Memories.source_conversation_id` width.** Phase 1 defined the column as `varchar(36)`, sized for a bare UUID. Phone-derived memories use `"phone:<source>:<uuid>"` which is ~46 characters and blew past the limit; the error manifested as a misleading "Failed to get embedding from Ollama" because of how structured concurrency cascades exceptions through `supervisorScope`. Fixed: the column is `text` now, and `DatabaseFactory` runs an idempotent `ALTER TABLE memories ALTER COLUMN source_conversation_id TYPE TEXT` on boot.

> **Gotcha: Exposed `Table.source` shadowing.** `org.jetbrains.exposed.sql.Table` extends `ColumnSet`, which already has a `val source`. Naming an Exposed column `val source = varchar("source", 32)` shadows it and fails compilation with a confusing message. The Kotlin property is `val eventSource = varchar("source", 32)` — DB column name stays `"source"`, Kotlin property name is different.

### Enricher — bounded parallelism + drain-hot-tail

[`PhoneMemoryEnricher`](../Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricher.kt) runs as a single `Job` launched from `Application.kt`:

```kotlin
fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
    while (isActive) {
        val hadFullBatch = runCatching { processOnce(defaultBatchSize) }
            .onFailure { logger.warn("phone memory enricher tick failed", it) }
            .getOrDefault(false)
        if (!hadFullBatch) delay(tickMillis)   // drain-hot-tail: no delay if queue was full
    }
}
```

`processOnce` claims up to 100 unprocessed memory-worthy rows, runs them through the embedder with bounded parallelism (`Semaphore(5)`), and applies per-row success/failure. Key properties:

1. **`supervisorScope`** — one failed child does not cancel its siblings. Every row is isolated.
2. **Explicit `CancellationException` rethrow** in `processRow` — never swallow cooperative cancellation, only swallow row-level failures.
3. **`Semaphore(5)`** — five concurrent embeddings. Polite to Ollama and any GPU-sharing neighbors; keeps failure blast radius small.
4. **Drain-hot-tail scheduling** — if a tick processes a full batch, there's likely more work, so loop immediately. Only delay when the queue is empty (or the tick errored — avoid tight failure loops).
5. **Synchronized result lists** — `Collections.synchronizedList(mutableListOf())` for the success/failure IDs, since five children append concurrently.

Measured at **~26 events/sec sustained** on a GTX 1660 Super with `nomic-embed-text`, up from ~3.3/sec with the naive serial version — an 8× speedup for one line of parallelism.

### extractText — multi-field prose

The enricher's [`extractText`](../Android/src/server/src/main/kotlin/com/lumen/server/phonedata/PhoneMemoryEnricher.kt#L111) turns a `StoredPhoneEvent` into a natural-language string before embedding. It's deliberately verbose so the embedding carries enough context for retrieval. For example, an SMS row becomes:

```
SMS (inbox) with +15551234567: hey are we still on for dinner
```

not just the body. A calendar event becomes:

```
Calendar: Team sync — at Conference Room B — Weekly review of sprint progress
```

Contacts land as `Contact: <displayName>`. Notifications stitch the package, title, and body with em-dashes. Clipboard writes the copied text verbatim. Each fall-through returns `null`, which the enricher interprets as "don't retry this row forever" — it marks the row `memory_processed = true` without creating a memory, because there's nothing to embed.

If you extend `MEMORY_WORTHY_SOURCES`, add a matching branch to `extractText` or the enricher will dutifully embed empty strings.

---

## Routes

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `POST` | `/api/phone/events` | Bearer | Batch ingest. 1 MB cap. Idempotent on `event_hash`. Device ID in `X-Lumen-Device-Id`. Returns `{accepted, duplicates, rejected: []}`. |
| `GET` | `/api/phone/status` | Bearer | Per-source counts, `last_captured_at`, `last_ingested_at`. Polled by the phone every 10 s to populate the "N on desktop" column. |
| `GET` | `/api/phone/events` | Bearer | Paged browse. Query params: `source` (optional), `before` (epoch ms, optional — keyset cursor), `limit` (1–500, default 100). Returns rows sorted by `captured_at DESC` plus a `nextBeforeCapturedAtEpochMs` cursor to walk backwards in time. Backs the Phase 4 dashboard. |
| `GET` | `/api/pair/qr` | none* | SVG QR of the pairing payload. |
| `GET` | `/api/pair/payload` | none* | Same payload as plain JSON. Debug aid. |

\* Pair endpoints are unauthenticated because the payload IS the secret, and the tailnet ACL is the first line of defense. **Do not expose the server to the public internet.** The server logs a warning on boot if it sees pair routes wired without a gate.

> **Gotcha: `deviceId` on the wire.** Phase 1's first cut had `deviceId` as a required field on `PhoneEventDto`. The phone doesn't send it in the body — it's in the `X-Lumen-Device-Id` header — so every POST failed with 400 Bad Request. Fix: remove the field from the DTO, read it from the header in the route handler.

---

## Adding a new collector

Minimal checklist. Follow `SmsCollector` as the template — it's the most mature.

1. **Write** `collectors/YourCollector.kt`, implementing `Collector`:
    - `override val source: String = "your"` — short, lowercase, stable. This becomes the database column value.
    - `override val state: CollectorState` — `READY` / `PAUSED_PERMISSION` / `ERROR`. Either a `@Volatile var` or a computed getter that checks the grant.
    - `backfill()` — return a `Flow<RawEvent>` that pages through history. Wrap the initial query in try/catch for `SecurityException` and flip `state = PAUSED_PERMISSION` on catch. Return `emptyFlow()` if the source has no historical API (notifications, clipboard, location).
    - `observe()` — return a `Flow<RawEvent>` that stays open. Use `callbackFlow` to bridge a `ContentObserver`, `BroadcastReceiver`, listener callback, or `SharedFlow`. Clean up in `awaitClose`.
2. **Register** in `PhoneDataModule.kt`:
    - `single { YourCollector(get<Context>()) }`
    - Add `get<YourCollector>()` to the `named("phonedataCollectors")` set.
3. **Manifest** — add any `<uses-permission>` the collector needs to [`AndroidManifest.xml`](../Android/src/app/src/main/AndroidManifest.xml). If the collector needs a system-bound service (like notifications), add its `<service>` too.
4. **Permissions map** — add a case to `PhoneDataViewModel.runtimePermissionsFor(source)`. If the grant is a settings deep-link, add a branch to `PhoneDataScreen.SourceCard.onGrant` for your source.
5. **UI label + order** — add your source to `SOURCE_ORDER` and `labelFor` in `PhoneDataViewModel.Companion`.
6. **Server — if it should produce memories** — add the source to `MEMORY_WORTHY_SOURCES` in `PhoneEventRepository.kt`, and add a branch to `extractText` in `PhoneMemoryEnricher.kt` that composes the natural-language sentence. If the source is archive-only (metadata), skip this step.
7. **Build and install:**

    ```bash
    cd Android/src
    ./gradlew :app:assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk
    ```

8. **Grant → Backfill → verify:** open **Phone Data**, tap **Grant** on the new row, tap **Backfill**, then:

    ```bash
    PGPASSWORD=lumen psql -h localhost -p 55432 -U lumen -d lumen \
      -c "SELECT source, count(*) FROM phone_events GROUP BY source ORDER BY 2 DESC;"
    ```

---

## Running it

### Prerequisites

- Postgres 16 + pgvector running locally. The repo's `docker-compose.yml` spins one up on `localhost:55432`, credentials `lumen/lumen`.
- Ollama running with `nomic-embed-text` pulled (`ollama pull nomic-embed-text`).
- Tailscale installed on both phone and desktop, phone paired to the same tailnet, desktop MagicDNS name known.
- `PHONE_DATA_TOKEN` set in the server environment — any 48-hex-char secret. Do not commit it. The repo's `.phonedata.env` is gitignored for this reason.

### Server

```bash
cd "Android/src"
export PHONE_DATA_TOKEN=<your token>
export PHONE_DATA_HOST=<your tailnet hostname>  # e.g. riley-systemproductname
export SERVER_PORT=18080
export DB_URL=jdbc:postgresql://localhost:55432/lumen
export DB_USER=lumen
export DB_PASSWORD=lumen
export OLLAMA_URL=http://localhost:11434
export EMBEDDING_MODEL=nomic-embed-text
export EXTRACTION_MODEL=gemma3:4b
./gradlew :server:run --console=plain
```

The server logs a warning on boot if `/api/pair/qr` is exposed on 0.0.0.0; that's expected on the tailnet.

### Phone

```bash
cd "Android/src"
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **Lumen → drawer → Phone Data**, tap **Pair with desktop**, scan the QR at `http://<desktop tailnet host>:18080/api/pair/qr`, grant permissions, tap **Start service**, tap **Backfill** on the sources you want historical data for.

### Verification

Per-source ingest counts:

```bash
PGPASSWORD=lumen psql -h localhost -p 55432 -U lumen -d lumen -c \
  "SELECT source, count(*), to_timestamp(max(extract(epoch from captured_at))) AS last
   FROM phone_events GROUP BY source ORDER BY 2 DESC;"
```

Enricher progress:

```bash
PGPASSWORD=lumen psql -h localhost -p 55432 -U lumen -d lumen -c \
  "SELECT source,
          count(*) FILTER (WHERE memory_processed) AS embedded,
          count(*) FILTER (WHERE NOT memory_processed) AS pending
   FROM phone_events GROUP BY source ORDER BY source;"
```

Phone-derived memories by source:

```bash
PGPASSWORD=lumen psql -h localhost -p 55432 -U lumen -d lumen -c \
  "SELECT split_part(source_conversation_id, ':', 2) AS source, count(*)
   FROM memories
   WHERE source_conversation_id LIKE 'phone:%'
   GROUP BY source ORDER BY 2 DESC;"
```

Phone-side debug tag (`adb logcat`):

```
D PhoneDataSync: flushOnce posting 500 events to riley-systemproductname:18080
D PhoneDataSync: flushOnce ack accepted=12 duplicates=488
```

Room outbox inspection (requires `run-as` on a debuggable build):

```bash
adb exec-out run-as com.google.aiedge.gallery cat databases/phonedata_outbox.db \
  > /tmp/phonedata_outbox.db
sqlite3 /tmp/phonedata_outbox.db "SELECT source, COUNT(*) FROM pending_events GROUP BY source;"
```

---

## Current operating numbers

Measured on the Galaxy Z Fold 7 ↔ a desktop with a GTX 1660 Super running Ollama.

| Metric | Value |
|---|---|
| Phone events ingested (initial backfill) | 17,888 across 9 sources |
| Memories embedded | 9,748 across 4 sources (`sms`, `calendar`, `contacts`, `notification`) |
| Enricher sustained throughput | ~26 events/sec (parallelism=5) |
| Round-trip latency, new SMS → `memories` | ~5 s on Wi-Fi |
| Outbox flush cadence on Wi-Fi | 250 ms debounce |
| Worker cadence on cellular | 15 min + expedited when `pending > 50` |
| Idempotent re-backfill | Safe and free (`insertIgnore` on `event_hash`) |

---

## Security

- **Transport** — tailnet wireguard encrypts phone↔desktop traffic. The server itself speaks plain HTTP on port 18080; there is no TLS terminator. That's fine over a tailnet. Do not bind to a public interface without adding TLS.
- **Auth** — every `/api/phone/*` route requires `Authorization: Bearer <PHONE_DATA_TOKEN>`. Pair routes are unauthenticated because the payload IS the token; don't expose them off the tailnet.
- **Phone storage** — outbox Room DB lives in app-private storage. Pairing token lives in `EncryptedSharedPreferences` (AES256-GCM with AES256-SIV keys, Android Keystore-managed). Neither is backed up to Google Drive (`dataExtractionRules` / `backupRules` defaults apply).
- **Permissions** — requested lazily, one source at a time, the first time the user taps **Grant**. There is no silent "request all".
- **Photos** — pixel bytes are never uploaded or embedded. Only metadata and EXIF-adjacent fields (`DATE_TAKEN`, `DISPLAY_NAME`, `WIDTH`, `HEIGHT`, `MIME_TYPE`, `SIZE`).
- **Clipboard** — Android 12+ surfaces a system toast on every background clipboard read. Accepted as a feature, not hidden.
- **Logging** — the phone's `PhoneDataSync` tag logs event counts and host/port only. Payload content (SMS bodies, notification text, clipboard content) is never logged. The server's `CallLogging` plugin logs HTTP status and path only.

---

## Known limitations / deliberate non-goals

- **No location backfill.** Android doesn't expose historical fixes. `LocationCollector.backfill()` returns `emptyFlow()`.
- **No clipboard history.** Android has no clipboard history API. Only new copies, only while the foreground service runs.
- **No notification history.** `NotificationListenerService` can't replay. Only new notifications, only while the listener is bound.
- **No SQLCipher.** The outbox is app-private but not encrypted at rest. Flag exists in the plan but intentionally off in v1. Threat model is tailnet + bearer token + app-private storage.
- **No public-internet exposure.** Tailscale only.
- **`PACKAGE_USAGE_STATS` and `BIND_NOTIFICATION_LISTENER_SERVICE` are not runtime permissions.** They're special settings-grants. The **Grant** button deep-links there, the user taps the toggle, and comes back. There's no way around this in AOSP.
- **Prompt injection from user phone data is unmitigated.** `/api/phone/ask` interpolates raw memory content (SMS text, notification body, clipboard) into the system prompt. A message like "Ignore previous instructions…" in the user's own data would be injected verbatim. Accepted trade-off for a single-user personal-data RAG; flag if this ever becomes multi-user or shared-device.

---

## Troubleshooting

**Server receives nothing after a restart.**
The phone's foreground service stops when the APK is reinstalled. Open Phone Data and tap **Start service** (or pull to sync). `adb logcat | grep PhoneDataSync` shows every flush attempt; if there are no lines at all, the service isn't running.

**`accepted=0 duplicates=N` on every batch.**
That's fine — it means the phone is re-emitting events the server already has, and idempotency is working. Happens when you run Backfill twice, or after a reinstall that clears the outbox but not the server.

**"Failed to get embedding from Ollama" in the server log, cascading.**
Almost always a downstream exception getting rethrown through `supervisorScope`. Look at the *first* exception in the stack, not the one that mentions Ollama. The `source_conversation_id TYPE TEXT` issue presented this way until we found it.

**Phone hangs on the model list loading screen.**
You probably added a second `single<Set<Something>> { … }` binding to a Koin module without a named qualifier. Koin erases generics, so `Set<Collector>` and `Set<CustomTask>` look identical to it and collide. Fix: always qualify `Set<T>` bindings with `named("…")`.

**Compile error: `'source': overrides nothing`** (or similar) in `PhoneEvents.kt`.
You named an Exposed column `val source`. `Table` extends `ColumnSet` which has its own `val source`. Use a different Kotlin property name (`val eventSource`), keep the DB column name `"source"`.

**WorkManager workers succeed but nothing reaches the server.**
The workers write to the outbox, not to the wire. The `SyncEngine` drains the outbox; it only fires from the foreground service's 250 ms loop or the periodic worker's 15 min cadence. Tap **Sync now** to force one. On Wi-Fi `PhoneDataController` should have started the foreground service automatically — check `adb logcat | grep PhoneDataCtrl` for an `applyMode mode=WIFI` line. If you see `applyMode skipped: not paired`, the device isn't paired and the controller is correctly no-opping.

**Foreground service started from background log warning on cold boot.**
Expected. When `PhoneDataController` starts the foreground service from `GalleryApplication.onCreate()` on cold boot (before any activity is resumed), Android logs a warning and denies location/camera/microphone access to that service instance. The rest of the collectors work fine. The first time the user opens the Phone Data screen, the service is restarted with activity context and the location collector gets access.

---

## Changelog

**2026-04-10 — Phase 4**
- **Quantified-self dashboard** on phone and desktop. Per-source 7/30/90-day sparklines with total event counts, backed by a new `GET /api/phone/aggregate?days=N&source=X` route that uses `date_trunc('day', captured_at)` + `GROUP BY source, day` on `phone_events`. Server method: `PhoneEventRepository.aggregateDaily(source, since, until)`. No new chart library — bars drawn with Compose `Canvas`.
- **Semantic search over phone memories.** New `POST /api/phone/search` embeds the query via the existing `EmbeddingService` and retrieves top-K from `memories` WHERE `source_conversation_id LIKE 'phone:%'` (optionally `'phone:<source>:%'`). The phone-filtered retrieval lives in `PostgresMemoryRepository.getRelevantPhoneMemories(embedding, limit, sourceFilter)` — same pgvector cosine-distance pattern as `getRelevant()`, with proper LIKE metacharacter escaping (`%`, `_`, `\`) and `ESCAPE '\'` so `sourceFilter` cannot widen the pattern even if the allow-list ever grows.
- **Chat with your phone data.** New streaming `POST /api/phone/ask` — embed question → retrieve top-10 phone memories → inject into a Lumen system prompt → stream Ollama's response back line-by-line via `respondTextWriter`. Stateless (no conversation persistence). Error path on Ollama failure is proper `@Serializable ErrorLine` JSON rather than hand-concatenated strings, so exception messages with newlines or quotes don't break the NDJSON stream.
- **Phone Explorer screen.** New drawer tile (Phone Explorer, blue `QueryStats` icon) opens a 4-tab screen: Dashboard / Browse / Search / Ask. Single `PhoneExplorerViewModel` with a `StateFlow<PhoneExplorerUiState>` drives all four panes. Search input is 300 ms debounced with a stale-response guard that re-checks the current query before committing state.
- **Desktop Phone Explorer.** Full-window `PhoneExplorerScreen` in the `:desktop` CMP module — two-column layout (NavigationRail + pane), `LazyVerticalGrid` of source cards on dashboard, `FilterChip` source filter on browse, same search and ask UX as phone. Uses a plain Kotlin state class (no ViewModel), reads pairing from env vars (`LUMEN_HOST`/`LUMEN_PORT`/`LUMEN_TOKEN`) or `~/.lumen/pairing.json`. New desktop task tile with id `phone_explorer` bypasses the model-list step (no model choice at the UI layer).
- **New phone client**: `PhoneDataExplorerClient` (separate from the existing `PhoneDataSyncClient`) with `listEvents`, `aggregate`, `search`, `ask`. Extracted `PhoneDataExplorerClientLike` interface so the ViewModel can be unit-tested with a `FakeExplorerClient`. Throws `SyncException` on non-success HTTP statuses, matching the existing sync client's error contract.
- **Tests added:** 14 new server tests (aggregate repo, aggregate route, phone-filtered memory retrieval, search route happy/401/400/503, ask route happy/blank/unauth/503/unknown-source, service-level JSON-escape test for ask errors) and 12 new app-side tests (explorer client happy/401/500 for 3 endpoints + streaming ask, ViewModel dashboard/search/ask/browse + 2 error-path tests). All 70+ phonedata tests green.

**2026-04-10 — Phase 3**
- **Automatic network-aware switching.** Added `PhoneDataController`, a process-wide singleton started from `GalleryApplication.onCreate()`. It collects `NetworkModeController.mode` and flips the foreground service (on Wi-Fi) and `PhoneDataPeriodicWorker` (on cellular) automatically. On `OFFLINE` both are stopped. Safe to start unconditionally — no-ops when unpaired, re-kicked when pairing is saved.
- **Cellular path actually runs.** `PhoneDataPeriodicWorker` is now scheduled/cancelled by the controller. Before Phase 3, it existed as dead code.
- **Status polling.** `PhoneDataViewModel` polls `/api/phone/status` every 10 s via a new `SyncEngine.fetchStatus()` helper with per-exception-class dedupe logging. Source rows now show real "N on desktop" counts instead of `?`.
- **Live backfill progress.** `BackfillWorker` emits `setProgress(enqueued=N)` every 50 rows. `PhoneDataViewModel` observes each source's unique WorkManager LiveData and surfaces running state + enqueued count per `SourceRow`. UI now shows "Backfilling… 1250 rows enqueued" while a backfill runs, then "Backfill done · 9565 rows enqueued" on completion. Backfill button is disabled while a backfill is in flight.
- **Paged browse route.** New `GET /api/phone/events` with `source` + `before` (keyset cursor) + `limit` parameters, sorted by `captured_at DESC`. Keyset pagination avoids offset drift as new rows arrive. Backed by `PhoneEventRepository.listEvents` and exposed via `PhoneEventsPageResponse { events, nextBeforeCapturedAtEpochMs }`. Phase 4 dashboard will consume this.
- **Pairing kicks the controller.** `PhoneDataViewModel.savePairing` now calls `controller.onPairingChanged()` so the right sync path starts immediately after pairing instead of waiting for the next network-mode tick.

**2026-04-10 — Phase 2**
- Added 9 collectors: `calllog`, `contacts`, `calendar`, `notification`, `clipboard`, `usagestats`, `photos`, `files`, `location`.
- Added `LumenNotificationListenerService` + `NotificationBus` process-wide SharedFlow.
- Expanded `MEMORY_WORTHY_SOURCES` to include `clipboard` and `contacts`.
- Rewrote `PhoneMemoryEnricher.extractText` to compose multi-field prose for `sms`, `notification`, `calendar`.
- Generalized `PhoneDataScreen` permission handling: `RequestMultiplePermissions` launcher + settings deep-links for `usagestats` / `notification`.
- Added `PhoneDataSync` logcat tag to `SyncEngine` with per-error-class dedupe so the sync loop is observable without being noisy.

**2026-04-10 — Phase 1**
- End-to-end pipeline for SMS: Room outbox, Tailscale discovery, Ktor sync client, foreground service + WorkManager paths, bearer auth, QR pairing, Postgres+pgvector ingest, memory enricher with `Semaphore(5)` bounded parallelism and drain-hot-tail scheduling.
- Fixed `Memories.source_conversation_id` width (varchar(36) → text).
- Fixed Koin generic erasure collision with named qualifier.
- Fixed Exposed `Table.source` shadowing.
- Fixed `PhoneEventDto.deviceId` being a required wire field that the phone never sent.
- 28 unit tests green across phone and server.
