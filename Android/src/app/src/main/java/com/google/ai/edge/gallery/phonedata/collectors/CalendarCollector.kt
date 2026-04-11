package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

class CalendarCollector(private val context: Context) : Collector {

	override val source: String = "calendar"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				CalendarContract.Events.CONTENT_URI,
				PROJECTION,
				null,
				null,
				"${CalendarContract.Events.DTSTART} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(CalendarContract.Events._ID)
			val titleCol = c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
			val descCol = c.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
			val locCol = c.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
			val startCol = c.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
			val endCol = c.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
			val calCol = c.getColumnIndexOrThrow(CalendarContract.Events.CALENDAR_ID)
			val allDayCol = c.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					val title = c.getString(titleCol).orEmpty()
					if (title.isBlank()) return@runCatching
					val start = c.getLong(startCol)
					val end = if (c.isNull(endCol)) 0L else c.getLong(endCol)
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = start,
							payload = mapOf(
								"id" to id,
								"title" to title,
								"description" to c.getString(descCol).orEmpty(),
								"location" to c.getString(locCol).orEmpty(),
								"startEpochMs" to start.toString(),
								"endEpochMs" to end.toString(),
								"calendarId" to c.getLong(calCol).toString(),
								"allDay" to (c.getInt(allDayCol) == 1).toString(),
							),
						)
					)
				}
			}
		}
		state = CollectorState.READY
	}

	override fun observe(): Flow<RawEvent> = callbackFlow {
		var lastSeenId = 0L
		val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
			override fun onChange(selfChange: Boolean) {
				val cursor = try {
					context.contentResolver.query(
						CalendarContract.Events.CONTENT_URI,
						PROJECTION,
						"${CalendarContract.Events._ID} > ?",
						arrayOf(lastSeenId.toString()),
						"${CalendarContract.Events._ID} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(CalendarContract.Events._ID)
					val titleCol = c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
					val descCol = c.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
					val locCol = c.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
					val startCol = c.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
					val endCol = c.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
					val calCol = c.getColumnIndexOrThrow(CalendarContract.Events.CALENDAR_ID)
					val allDayCol = c.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
					while (c.moveToNext()) {
						val id = c.getLong(idCol)
						lastSeenId = maxOf(lastSeenId, id)
						runCatching {
							val title = c.getString(titleCol).orEmpty()
							if (title.isBlank()) return@runCatching
							val start = c.getLong(startCol)
							val end = if (c.isNull(endCol)) 0L else c.getLong(endCol)
							trySend(
								RawEvent(
									source = source,
									naturalId = id.toString(),
									capturedAtEpochMs = start,
									payload = mapOf(
										"id" to id.toString(),
										"title" to title,
										"description" to c.getString(descCol).orEmpty(),
										"location" to c.getString(locCol).orEmpty(),
										"startEpochMs" to start.toString(),
										"endEpochMs" to end.toString(),
										"calendarId" to c.getLong(calCol).toString(),
										"allDay" to (c.getInt(allDayCol) == 1).toString(),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, observer)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	companion object {
		private val PROJECTION = arrayOf(
			CalendarContract.Events._ID,
			CalendarContract.Events.TITLE,
			CalendarContract.Events.DESCRIPTION,
			CalendarContract.Events.EVENT_LOCATION,
			CalendarContract.Events.DTSTART,
			CalendarContract.Events.DTEND,
			CalendarContract.Events.CALENDAR_ID,
			CalendarContract.Events.ALL_DAY,
		)
	}
}
