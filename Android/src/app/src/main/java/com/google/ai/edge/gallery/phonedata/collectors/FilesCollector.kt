package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow

class FilesCollector(private val context: Context) : Collector {

	override val source: String = "files"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	private val contentUri = MediaStore.Files.getContentUri("external")

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				contentUri,
				PROJECTION,
				// Non-media documents/audio indexed by MediaStore (media permissions allow
				// media types; documents work via public MediaStore on scoped storage).
				"${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?, ?)",
				arrayOf(
					MediaStore.Files.FileColumns.MEDIA_TYPE_DOCUMENT.toString(),
					MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString(),
					MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
				),
				"${MediaStore.Files.FileColumns.DATE_ADDED} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
			val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
			val mimeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
			val sizeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
			val dateAddedCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
			val mediaTypeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					val name = c.getString(nameCol).orEmpty()
					if (name.isBlank()) return@runCatching
					val dateAdded = c.getLong(dateAddedCol) * 1000L
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = dateAdded,
							payload = mapOf(
								"id" to id,
								"displayName" to name,
								"mimeType" to c.getString(mimeCol).orEmpty(),
								"sizeBytes" to c.getLong(sizeCol).toString(),
								"mediaType" to mediaTypeString(c.getInt(mediaTypeCol)),
								"dateAddedEpochMs" to dateAdded.toString(),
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
						contentUri,
						PROJECTION,
						"${MediaStore.Files.FileColumns._ID} > ? AND " +
							"${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?, ?)",
						arrayOf(
							lastSeenId.toString(),
							MediaStore.Files.FileColumns.MEDIA_TYPE_DOCUMENT.toString(),
							MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString(),
							MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
						),
						"${MediaStore.Files.FileColumns._ID} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
					val nameCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
					val mimeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
					val sizeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
					val dateAddedCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
					val mediaTypeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
					while (c.moveToNext()) {
						val id = c.getLong(idCol)
						lastSeenId = maxOf(lastSeenId, id)
						runCatching {
							val name = c.getString(nameCol).orEmpty()
							if (name.isBlank()) return@runCatching
							val dateAdded = c.getLong(dateAddedCol) * 1000L
							trySend(
								RawEvent(
									source = source,
									naturalId = id.toString(),
									capturedAtEpochMs = dateAdded,
									payload = mapOf(
										"id" to id.toString(),
										"displayName" to name,
										"mimeType" to c.getString(mimeCol).orEmpty(),
										"sizeBytes" to c.getLong(sizeCol).toString(),
										"mediaType" to mediaTypeString(c.getInt(mediaTypeCol)),
										"dateAddedEpochMs" to dateAdded.toString(),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(contentUri, true, observer)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	private fun mediaTypeString(mt: Int): String = when (mt) {
		MediaStore.Files.FileColumns.MEDIA_TYPE_DOCUMENT -> "document"
		MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> "audio"
		MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> "video"
		MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> "image"
		MediaStore.Files.FileColumns.MEDIA_TYPE_PLAYLIST -> "playlist"
		else -> "other"
	}

	companion object {
		private val PROJECTION = arrayOf(
			MediaStore.Files.FileColumns._ID,
			MediaStore.Files.FileColumns.DISPLAY_NAME,
			MediaStore.Files.FileColumns.MIME_TYPE,
			MediaStore.Files.FileColumns.SIZE,
			MediaStore.Files.FileColumns.DATE_ADDED,
			MediaStore.Files.FileColumns.MEDIA_TYPE,
		)
	}
}
