package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

class CallLogCollector(private val context: Context) : Collector {

	override val source: String = "calllog"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				CallLog.Calls.CONTENT_URI,
				PROJECTION,
				null,
				null,
				"${CallLog.Calls.DATE} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(CallLog.Calls._ID)
			val numberCol = c.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
			val nameCol = c.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
			val dateCol = c.getColumnIndexOrThrow(CallLog.Calls.DATE)
			val durationCol = c.getColumnIndexOrThrow(CallLog.Calls.DURATION)
			val typeCol = c.getColumnIndexOrThrow(CallLog.Calls.TYPE)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = c.getLong(dateCol),
							payload = mapOf(
								"id" to id,
								"number" to c.getString(numberCol).orEmpty(),
								"cachedName" to c.getString(nameCol).orEmpty(),
								"durationSec" to c.getLong(durationCol).toString(),
								"type" to callTypeString(c.getInt(typeCol)),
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
						CallLog.Calls.CONTENT_URI,
						PROJECTION,
						"${CallLog.Calls._ID} > ?",
						arrayOf(lastSeenId.toString()),
						"${CallLog.Calls._ID} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(CallLog.Calls._ID)
					val numberCol = c.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
					val nameCol = c.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
					val dateCol = c.getColumnIndexOrThrow(CallLog.Calls.DATE)
					val durationCol = c.getColumnIndexOrThrow(CallLog.Calls.DURATION)
					val typeCol = c.getColumnIndexOrThrow(CallLog.Calls.TYPE)
					while (c.moveToNext()) {
						val id = c.getLong(idCol)
						lastSeenId = maxOf(lastSeenId, id)
						runCatching {
							trySend(
								RawEvent(
									source = source,
									naturalId = id.toString(),
									capturedAtEpochMs = c.getLong(dateCol),
									payload = mapOf(
										"id" to id.toString(),
										"number" to c.getString(numberCol).orEmpty(),
										"cachedName" to c.getString(nameCol).orEmpty(),
										"durationSec" to c.getLong(durationCol).toString(),
										"type" to callTypeString(c.getInt(typeCol)),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	private fun callTypeString(type: Int): String = when (type) {
		CallLog.Calls.INCOMING_TYPE -> "incoming"
		CallLog.Calls.OUTGOING_TYPE -> "outgoing"
		CallLog.Calls.MISSED_TYPE -> "missed"
		CallLog.Calls.VOICEMAIL_TYPE -> "voicemail"
		CallLog.Calls.REJECTED_TYPE -> "rejected"
		CallLog.Calls.BLOCKED_TYPE -> "blocked"
		else -> "other"
	}

	companion object {
		private val PROJECTION = arrayOf(
			CallLog.Calls._ID,
			CallLog.Calls.NUMBER,
			CallLog.Calls.CACHED_NAME,
			CallLog.Calls.DATE,
			CallLog.Calls.DURATION,
			CallLog.Calls.TYPE,
		)
	}
}
