package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

class SmsCollector(private val context: Context) : Collector {

	override val source: String = "sms"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				Telephony.Sms.CONTENT_URI,
				PROJECTION,
				null,
				null,
				"${Telephony.Sms.DATE} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(Telephony.Sms._ID)
			val addrCol = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
			val bodyCol = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
			val dateCol = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
			val typeCol = c.getColumnIndexOrThrow(Telephony.Sms.TYPE)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					val address = c.getString(addrCol).orEmpty()
					val body = c.getString(bodyCol).orEmpty()
					val date = c.getLong(dateCol)
					val direction = when (c.getInt(typeCol)) {
						Telephony.Sms.MESSAGE_TYPE_INBOX -> "inbox"
						Telephony.Sms.MESSAGE_TYPE_SENT -> "sent"
						Telephony.Sms.MESSAGE_TYPE_DRAFT -> "draft"
						Telephony.Sms.MESSAGE_TYPE_OUTBOX -> "outbox"
						Telephony.Sms.MESSAGE_TYPE_FAILED -> "failed"
						else -> "other"
					}
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = date,
							payload = mapOf(
								"id" to id,
								"address" to address,
								"body" to body,
								"direction" to direction,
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
						Telephony.Sms.CONTENT_URI,
						PROJECTION,
						"${Telephony.Sms._ID} > ?",
						arrayOf(lastSeenId.toString()),
						"${Telephony.Sms._ID} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(Telephony.Sms._ID)
					val addrCol = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
					val bodyCol = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
					val dateCol = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
					val typeCol = c.getColumnIndexOrThrow(Telephony.Sms.TYPE)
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
										"address" to c.getString(addrCol).orEmpty(),
										"body" to c.getString(bodyCol).orEmpty(),
										"direction" to (when (c.getInt(typeCol)) {
											Telephony.Sms.MESSAGE_TYPE_INBOX -> "inbox"
											Telephony.Sms.MESSAGE_TYPE_SENT -> "sent"
											else -> "other"
										}),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	companion object {
		private val PROJECTION = arrayOf(
			Telephony.Sms._ID,
			Telephony.Sms.ADDRESS,
			Telephony.Sms.BODY,
			Telephony.Sms.DATE,
			Telephony.Sms.TYPE,
		)
	}
}
