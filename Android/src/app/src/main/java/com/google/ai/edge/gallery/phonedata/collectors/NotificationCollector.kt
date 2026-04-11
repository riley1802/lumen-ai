package com.google.ai.edge.gallery.phonedata.collectors

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import com.google.ai.edge.gallery.phonedata.services.LumenNotificationListenerService
import com.google.ai.edge.gallery.phonedata.services.NotificationBus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class NotificationCollector(private val context: Context) : Collector {

	override val source: String = "notification"

	override val state: CollectorState
		get() = if (isListenerEnabled(context)) CollectorState.READY else CollectorState.PAUSED_PERMISSION

	// Android doesn't expose posted-notification history. Backfill is a no-op.
	override suspend fun backfill(): Flow<RawEvent> = emptyFlow()

	override fun observe(): Flow<RawEvent> = NotificationBus.events

	companion object {
		fun isListenerEnabled(context: Context): Boolean {
			val flat = Settings.Secure.getString(
				context.contentResolver,
				"enabled_notification_listeners",
			) ?: return false
			val expected = ComponentName(context, LumenNotificationListenerService::class.java)
				.flattenToString()
			return flat.split(":").any { it.equals(expected, ignoreCase = true) }
		}
	}
}
