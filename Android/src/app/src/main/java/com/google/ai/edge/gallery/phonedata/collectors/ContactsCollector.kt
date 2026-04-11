package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

class ContactsCollector(private val context: Context) : Collector {

	override val source: String = "contacts"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				ContactsContract.Contacts.CONTENT_URI,
				PROJECTION,
				null,
				null,
				"${ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(ContactsContract.Contacts._ID)
			val nameCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)
			val updatedCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)
			val hasPhoneCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.HAS_PHONE_NUMBER)
			val starredCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.STARRED)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					val name = c.getString(nameCol).orEmpty()
					if (name.isBlank()) return@runCatching
					val updated = c.getLong(updatedCol)
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = updated,
							payload = mapOf(
								"id" to id,
								"displayName" to name,
								"hasPhoneNumber" to (c.getInt(hasPhoneCol) == 1).toString(),
								"starred" to (c.getInt(starredCol) == 1).toString(),
							),
						)
					)
				}
			}
		}
		state = CollectorState.READY
	}

	override fun observe(): Flow<RawEvent> = callbackFlow {
		var lastSeenUpdated = 0L
		val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
			override fun onChange(selfChange: Boolean) {
				val cursor = try {
					context.contentResolver.query(
						ContactsContract.Contacts.CONTENT_URI,
						PROJECTION,
						"${ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP} > ?",
						arrayOf(lastSeenUpdated.toString()),
						"${ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(ContactsContract.Contacts._ID)
					val nameCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)
					val updatedCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)
					val hasPhoneCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.HAS_PHONE_NUMBER)
					val starredCol = c.getColumnIndexOrThrow(ContactsContract.Contacts.STARRED)
					while (c.moveToNext()) {
						val id = c.getLong(idCol)
						val updated = c.getLong(updatedCol)
						lastSeenUpdated = maxOf(lastSeenUpdated, updated)
						runCatching {
							val name = c.getString(nameCol).orEmpty()
							if (name.isBlank()) return@runCatching
							trySend(
								RawEvent(
									source = source,
									naturalId = id.toString(),
									capturedAtEpochMs = updated,
									payload = mapOf(
										"id" to id.toString(),
										"displayName" to name,
										"hasPhoneNumber" to (c.getInt(hasPhoneCol) == 1).toString(),
										"starred" to (c.getInt(starredCol) == 1).toString(),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	companion object {
		private val PROJECTION = arrayOf(
			ContactsContract.Contacts._ID,
			ContactsContract.Contacts.DISPLAY_NAME,
			ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP,
			ContactsContract.Contacts.HAS_PHONE_NUMBER,
			ContactsContract.Contacts.STARRED,
		)
	}
}
