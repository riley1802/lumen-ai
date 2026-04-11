package com.lumen.server.phonedata

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.jetbrains.exposed.sql.LongColumnType
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.VarCharColumnType
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.count
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.max
import org.jetbrains.exposed.sql.select
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.statements.StatementType
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update

private val MEMORY_WORTHY_SOURCES = setOf("sms", "notification", "calendar", "clipboard", "contacts")

interface PhoneEventRepository {
	fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck
	fun status(): List<PhoneSourceStatus>
	fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent>
	fun markMemoryProcessed(ids: List<String>)
	fun bumpMemoryAttempts(ids: List<String>)
	fun listEvents(
		source: String?,
		beforeCapturedAtEpochMs: Long?,
		limit: Int,
	): List<BrowsedPhoneEvent>
	fun aggregateDaily(
		source: String?,
		sinceEpochMs: Long,
		untilEpochMs: Long,
	): List<PhoneDailyBucket>
}

data class PhoneDailyBucket(
	val source: String,
	val dayEpochMs: Long,
	val count: Long,
)

data class BrowsedPhoneEvent(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val ingestedAtEpochMs: Long,
	val memoryProcessed: Boolean,
	val payload: Map<String, String>,
)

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

	override fun listEvents(
		source: String?,
		beforeCapturedAtEpochMs: Long?,
		limit: Int,
	): List<BrowsedPhoneEvent> = transaction {
		val boundedLimit = limit.coerceIn(1, 500)
		val cutoff = beforeCapturedAtEpochMs?.let { Instant.fromEpochMilliseconds(it) }
		PhoneEvents
			.select {
				val sourceMatches = if (source != null) PhoneEvents.eventSource eq source else Op.TRUE
				val beforeMatches = if (cutoff != null) PhoneEvents.capturedAt less cutoff else Op.TRUE
				sourceMatches and beforeMatches
			}
			.orderBy(PhoneEvents.capturedAt to SortOrder.DESC)
			.limit(boundedLimit)
			.map { row ->
				BrowsedPhoneEvent(
					id = row[PhoneEvents.id],
					source = row[PhoneEvents.eventSource],
					eventHash = row[PhoneEvents.eventHash],
					capturedAtEpochMs = row[PhoneEvents.capturedAt].toEpochMilliseconds(),
					ingestedAtEpochMs = row[PhoneEvents.ingestedAt].toEpochMilliseconds(),
					memoryProcessed = row[PhoneEvents.memoryProcessed],
					payload = row[PhoneEvents.payload],
				)
			}
	}

	override fun aggregateDaily(
		source: String?,
		sinceEpochMs: Long,
		untilEpochMs: Long,
	): List<PhoneDailyBucket> = transaction {
		val buckets = mutableListOf<PhoneDailyBucket>()
		val sourceClause = if (source != null) "AND source = ?" else ""
		val sql = """
			SELECT source,
			       EXTRACT(EPOCH FROM date_trunc('day', captured_at)) * 1000 AS day_ms,
			       COUNT(*) AS cnt
			FROM phone_events
			WHERE captured_at >= to_timestamp(? / 1000.0)
			  AND captured_at <  to_timestamp(? / 1000.0)
			  $sourceClause
			GROUP BY source, day_ms
			ORDER BY day_ms ASC, source ASC
		""".trimIndent()
		val params = buildList<Pair<org.jetbrains.exposed.sql.IColumnType, Any?>> {
			add(LongColumnType() to sinceEpochMs)
			add(LongColumnType() to untilEpochMs)
			if (source != null) add(VarCharColumnType(32) to source)
		}
		exec(sql, params, StatementType.SELECT) { rs ->
			while (rs.next()) {
				buckets += PhoneDailyBucket(
					source = rs.getString("source"),
					dayEpochMs = rs.getDouble("day_ms").toLong(),
					count = rs.getLong("cnt"),
				)
			}
		}
		buckets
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
