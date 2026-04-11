package com.lumen.server.phonedata

import kotlinx.serialization.Serializable

@Serializable
data class PhoneSearchRequest(
	val query: String,
	val source: String? = null,
	val limit: Int = 20,
)

@Serializable
data class PhoneSearchHitDto(
	val memoryId: String,
	val content: String,
	val sourceConversationId: String,
	val createdAtEpochMs: Long,
)

@Serializable
data class PhoneSearchResponse(
	val hits: List<PhoneSearchHitDto>,
	val query: String,
)
