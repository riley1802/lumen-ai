package com.lumen.server.phonedata

import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.json.jsonb
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp

private val phoneJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

object PhoneEvents : Table("phone_events") {
	val id = varchar("id", 36)
	val eventSource = varchar("source", 32)
	val eventHash = varchar("event_hash", 64).uniqueIndex()
	val deviceId = varchar("device_id", 64)
	val capturedAt = timestamp("captured_at")
	val ingestedAt = timestamp("ingested_at")
	val memoryProcessed = bool("memory_processed").default(false)
	val memoryAttempts = integer("memory_attempts").default(0)
	val payload = jsonb<Map<String, String>>("payload", phoneJson)

	override val primaryKey = PrimaryKey(id)
}
