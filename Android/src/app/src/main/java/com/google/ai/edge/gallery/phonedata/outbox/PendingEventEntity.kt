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
