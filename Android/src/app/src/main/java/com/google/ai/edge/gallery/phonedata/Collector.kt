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
