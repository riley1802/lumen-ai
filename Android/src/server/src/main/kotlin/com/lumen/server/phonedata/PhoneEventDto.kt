package com.lumen.server.phonedata

import kotlinx.serialization.Serializable

@Serializable
data class PhoneEventDto(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val payload: Map<String, String>,
	// deviceId is NOT on the wire — it's read from the X-Lumen-Device-Id header by PhoneRoutes
	// and passed into the repository as a separate upsertBatch() argument.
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

@Serializable
data class BrowsedPhoneEventDto(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val ingestedAtEpochMs: Long,
	val memoryProcessed: Boolean,
	val payload: Map<String, String>,
)

@Serializable
data class PhoneEventsPageResponse(
	val events: List<BrowsedPhoneEventDto>,
	/** Epoch millis of the oldest row in this page; pass as `before` to fetch the next page. */
	val nextBeforeCapturedAtEpochMs: Long?,
)
