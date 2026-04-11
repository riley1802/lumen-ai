package com.google.ai.edge.gallery.phonedata.outbox

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingEventDao {

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertIgnore(event: PendingEventEntity)

	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertIgnoreAll(events: List<PendingEventEntity>)

	@Query("SELECT * FROM pending_events ORDER BY capturedAtEpochMs ASC LIMIT :limit")
	suspend fun peek(limit: Int): List<PendingEventEntity>

	@Query("DELETE FROM pending_events WHERE id IN (:ids)")
	suspend fun deleteByIds(ids: List<String>)

	@Query("SELECT COUNT(*) FROM pending_events")
	suspend fun pendingCount(): Int

	@Query("SELECT COUNT(*) FROM pending_events")
	fun pendingCountFlow(): Flow<Int>
}
