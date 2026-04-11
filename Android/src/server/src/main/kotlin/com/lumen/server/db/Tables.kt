package com.lumen.server.db

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.kotlin.datetime.timestamp

object Conversations : Table("conversations") {
	val id = varchar("id", 36)
	val title = varchar("title", 500).nullable()
	val createdAt = timestamp("created_at")
	val updatedAt = timestamp("updated_at")
	val deviceOrigin = varchar("device_origin", 50)

	override val primaryKey = PrimaryKey(id)
}

object Messages : Table("messages") {
	val id = varchar("id", 36)
	val conversationId = varchar("conversation_id", 36).references(Conversations.id)
	val role = varchar("role", 20)
	val content = text("content")
	val imageBytes = blob("image_bytes").nullable()
	val isThinking = bool("is_thinking").default(false)
	val createdAt = timestamp("created_at")
	val ordering = integer("ordering")

	override val primaryKey = PrimaryKey(id)
}

object Memories : Table("memories") {
	val id = varchar("id", 36)
	val content = text("content")
	// text (not varchar(36)) because phone-data memories use
	// "phone:<source>:<uuid>" = ~46 chars, overflowing a 36-char limit.
	val sourceConversationId = text("source_conversation_id").nullable()
	val createdAt = timestamp("created_at")
	// Note: the `embedding vector(768)` column is added via raw SQL
	// since Exposed doesn't have native pgvector support.

	override val primaryKey = PrimaryKey(id)
}
