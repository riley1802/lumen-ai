package com.google.ai.edge.gallery.phonedata.services

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * System-bound listener that forwards posted notifications into a process-wide
 * shared flow. The NotificationCollector subscribes to this flow; this class
 * only handles the Android lifecycle and payload extraction.
 */
class LumenNotificationListenerService : NotificationListenerService() {

	override fun onNotificationPosted(sbn: StatusBarNotification) {
		runCatching { emitEvent(sbn) }
	}

	private fun emitEvent(sbn: StatusBarNotification) {
		val extras = sbn.notification.extras ?: return
		val title = extras.getCharSequence("android.title")?.toString().orEmpty()
		val text = extras.getCharSequence("android.text")?.toString().orEmpty()
		val bigText = extras.getCharSequence("android.bigText")?.toString().orEmpty()
		val pkg = sbn.packageName.orEmpty()
		val postedAt = sbn.postTime
		val key = sbn.key ?: "${pkg}:${sbn.id}:$postedAt"
		val combinedText = bigText.ifBlank { text }
		if (title.isBlank() && combinedText.isBlank()) return
		if (pkg == packageName) return  // skip our own notifications
		NotificationBus.emit(
			RawEvent(
				source = "notification",
				naturalId = key,
				capturedAtEpochMs = postedAt,
				payload = mapOf(
					"key" to key,
					"package" to pkg,
					"title" to title,
					"text" to combinedText,
					"id" to sbn.id.toString(),
					"tag" to (sbn.tag ?: ""),
				),
			),
		)
	}
}

object NotificationBus {
	private val _events = MutableSharedFlow<RawEvent>(
		replay = 0,
		extraBufferCapacity = 256,
		onBufferOverflow = BufferOverflow.DROP_OLDEST,
	)
	val events: SharedFlow<RawEvent> = _events.asSharedFlow()

	fun emit(event: RawEvent) {
		_events.tryEmit(event)
	}
}
