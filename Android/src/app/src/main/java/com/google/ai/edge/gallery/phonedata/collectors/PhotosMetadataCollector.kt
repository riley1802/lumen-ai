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

class PhotosMetadataCollector(private val context: Context) : Collector {

	override val source: String = "photos"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = flow {
		val cursor = try {
			context.contentResolver.query(
				MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
				PROJECTION,
				null,
				null,
				"${MediaStore.Images.Media.DATE_TAKEN} ASC",
			)
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			return@flow
		}
		cursor?.use { c ->
			val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
			val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
			val dateTakenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
			val dateAddedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
			val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
			val widthCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
			val heightCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
			val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
			while (c.moveToNext()) {
				runCatching {
					val id = c.getLong(idCol).toString()
					// DATE_TAKEN is already epoch ms; DATE_ADDED is epoch seconds.
					val dateTaken = if (c.isNull(dateTakenCol)) 0L else c.getLong(dateTakenCol)
					val dateAdded = c.getLong(dateAddedCol) * 1000L
					val captured = if (dateTaken > 0L) dateTaken else dateAdded
					emit(
						RawEvent(
							source = source,
							naturalId = id,
							capturedAtEpochMs = captured,
							payload = mapOf(
								"id" to id,
								"displayName" to c.getString(nameCol).orEmpty(),
								"mimeType" to c.getString(mimeCol).orEmpty(),
								"sizeBytes" to c.getLong(sizeCol).toString(),
								"width" to c.getInt(widthCol).toString(),
								"height" to c.getInt(heightCol).toString(),
								"dateTakenEpochMs" to dateTaken.toString(),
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
						MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
						PROJECTION,
						"${MediaStore.Images.Media._ID} > ?",
						arrayOf(lastSeenId.toString()),
						"${MediaStore.Images.Media._ID} ASC",
					)
				} catch (e: SecurityException) {
					state = CollectorState.PAUSED_PERMISSION
					return
				}
				cursor?.use { c ->
					val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
					val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
					val dateTakenCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
					val dateAddedCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
					val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
					val widthCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
					val heightCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
					val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
					while (c.moveToNext()) {
						val id = c.getLong(idCol)
						lastSeenId = maxOf(lastSeenId, id)
						runCatching {
							val dateTaken = if (c.isNull(dateTakenCol)) 0L else c.getLong(dateTakenCol)
							val dateAdded = c.getLong(dateAddedCol) * 1000L
							val captured = if (dateTaken > 0L) dateTaken else dateAdded
							trySend(
								RawEvent(
									source = source,
									naturalId = id.toString(),
									capturedAtEpochMs = captured,
									payload = mapOf(
										"id" to id.toString(),
										"displayName" to c.getString(nameCol).orEmpty(),
										"mimeType" to c.getString(mimeCol).orEmpty(),
										"sizeBytes" to c.getLong(sizeCol).toString(),
										"width" to c.getInt(widthCol).toString(),
										"height" to c.getInt(heightCol).toString(),
										"dateTakenEpochMs" to dateTaken.toString(),
										"dateAddedEpochMs" to dateAdded.toString(),
									),
								)
							)
						}
					}
				}
			}
		}
		context.contentResolver.registerContentObserver(
			MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer,
		)
		awaitClose { context.contentResolver.unregisterContentObserver(observer) }
	}

	companion object {
		private val PROJECTION = arrayOf(
			MediaStore.Images.Media._ID,
			MediaStore.Images.Media.DISPLAY_NAME,
			MediaStore.Images.Media.DATE_TAKEN,
			MediaStore.Images.Media.DATE_ADDED,
			MediaStore.Images.Media.SIZE,
			MediaStore.Images.Media.WIDTH,
			MediaStore.Images.Media.HEIGHT,
			MediaStore.Images.Media.MIME_TYPE,
		)
	}
}
