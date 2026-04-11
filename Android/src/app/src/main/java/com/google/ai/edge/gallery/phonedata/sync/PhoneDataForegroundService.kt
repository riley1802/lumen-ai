package com.google.ai.edge.gallery.phonedata.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.android.ext.android.inject
import org.koin.core.qualifier.named
import java.util.UUID

private const val CHANNEL_ID = "phonedata_sync"
private const val NOTIF_ID = 4711

class PhoneDataForegroundService : Service() {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val collectors: Set<Collector> by inject(named("phonedataCollectors"))
	private val dao: PendingEventDao by inject()
	private val syncEngine: SyncEngine by inject()
	private val json = Json { encodeDefaults = true }

	override fun onBind(intent: Intent?): IBinder? = null

	override fun onCreate() {
		super.onCreate()
		startForeground(NOTIF_ID, buildNotification())
		scope.launch { observeAndPersist() }
		scope.launch { debounceFlush() }
	}

	override fun onDestroy() {
		scope.cancel()
		super.onDestroy()
	}

	private suspend fun observeAndPersist() {
		val merged = collectors.map { it.observe() }.merge()
		merged.collect { raw ->
			dao.insertIgnore(
				PendingEventEntity(
					id = UUID.randomUUID().toString(),
					source = raw.source,
					eventHash = raw.eventHash,
					capturedAtEpochMs = raw.capturedAtEpochMs,
					payloadJson = json.encodeToString(raw.payload),
					attempts = 0,
					lastError = null,
				)
			)
		}
	}

	private suspend fun debounceFlush() {
		while (scope.isActive) {
			delay(250)
			if (dao.pendingCount() > 0) {
				syncEngine.flushOnce(batchSize = 500)
			}
		}
	}

	private fun buildNotification(): Notification {
		val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
		nm.createNotificationChannel(
			NotificationChannel(CHANNEL_ID, "Phone Data Sync", NotificationManager.IMPORTANCE_MIN).apply {
				description = "Streams phone data to your Lumen desktop in real time."
			}
		)
		return NotificationCompat.Builder(this, CHANNEL_ID)
			.setContentTitle("Lumen — Phone Data Sync")
			.setContentText("Streaming events to desktop")
			.setSmallIcon(R.mipmap.ic_launcher)
			.setOngoing(true)
			.setPriority(NotificationCompat.PRIORITY_MIN)
			.build()
	}

	companion object {
		fun start(context: Context) {
			context.startForegroundService(Intent(context, PhoneDataForegroundService::class.java))
		}
		fun stop(context: Context) {
			context.stopService(Intent(context, PhoneDataForegroundService::class.java))
		}
	}
}
