package com.lumen.shared.data

import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class Conversation(
	val id: String,
	val title: String?,
	val createdAt: Instant,
	val updatedAt: Instant,
	val deviceOrigin: String,
)

@Serializable
data class ConversationSummary(
	val id: String,
	val title: String?,
	val updatedAt: Instant,
	val messageCount: Int,
	val lastMessage: String?,
)
