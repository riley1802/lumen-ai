package com.lumen.shared.data

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class MemoryEntry(
	val id: String,
	val content: String,
	val sourceConversationId: String?,
	val createdAt: Instant,
)
