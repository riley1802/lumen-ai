package com.google.ai.edge.gallery.phonedata.outbox

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
	entities = [PendingEventEntity::class],
	version = 1,
	exportSchema = false,
)
abstract class OutboxDatabase : RoomDatabase() {
	abstract fun pendingEventDao(): PendingEventDao

	companion object {
		fun create(context: Context): OutboxDatabase =
			Room.databaseBuilder(context, OutboxDatabase::class.java, "phonedata_outbox.db").build()
	}
}
