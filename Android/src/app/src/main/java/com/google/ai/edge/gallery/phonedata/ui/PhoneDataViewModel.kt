package com.google.ai.edge.gallery.phonedata.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.os.Build
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.collectors.NotificationCollector
import com.google.ai.edge.gallery.phonedata.collectors.UsageStatsCollector
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import com.google.ai.edge.gallery.phonedata.sync.BackfillWorker
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataForegroundService
import com.google.ai.edge.gallery.phonedata.sync.SyncEngine
import com.google.ai.edge.gallery.phonedata.sync.SyncSourceStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SourceRow(
	val source: String,
	val label: String,
	val collectorState: CollectorState,
	val permissionGranted: Boolean,
	val pendingLocal: Int,
	val totalRemote: Long?,
	val lastIngestedEpochMs: Long?,
)

data class PhoneDataUiState(
	val pairing: PairingState,
	val rows: List<SourceRow>,
	val recentEvents: List<PendingEventEntity>,
	val statusError: String?,
)

class PhoneDataViewModel(
	app: Application,
	private val pairingStore: PairingStore,
	private val collectors: Set<Collector>,
	private val dao: PendingEventDao,
	private val syncEngine: SyncEngine,
) : AndroidViewModel(app) {

	private val _state = MutableStateFlow(initialState())
	val state: StateFlow<PhoneDataUiState> = _state.asStateFlow()

	init {
		refresh()
	}

	fun refresh() {
		viewModelScope.launch {
			val pairing = pairingStore.read()
			val pending = dao.peek(100)
			val statusByName: Map<String, SyncSourceStatus> = emptyMap()  // Phase 1 stub; see note below
			val rows = collectors.sortedBy { SOURCE_ORDER[it.source] ?: 999 }.map { c ->
				SourceRow(
					source = c.source,
					label = labelFor(c.source),
					collectorState = c.state,
					permissionGranted = isPermissionGranted(c.source),
					pendingLocal = pending.count { it.source == c.source },
					totalRemote = statusByName[c.source]?.count,
					lastIngestedEpochMs = statusByName[c.source]?.lastIngestedAtEpochMs,
				)
			}
			_state.value = PhoneDataUiState(
				pairing = pairing,
				rows = rows,
				recentEvents = pending,
				statusError = null,
			)
		}
	}

	fun syncNow() {
		viewModelScope.launch {
			syncEngine.flushOnce(batchSize = 500)
			refresh()
		}
	}

	fun startForegroundService() {
		PhoneDataForegroundService.start(getApplication())
	}

	fun backfill(source: String) {
		BackfillWorker.enqueue(getApplication(), source)
	}

	fun savePairing(host: String, port: Int, token: String, deviceId: String) {
		pairingStore.save(host, port, token, deviceId)
		refresh()
	}

	private fun initialState() = PhoneDataUiState(
		pairing = pairingStore.read(),
		rows = emptyList(),
		recentEvents = emptyList(),
		statusError = null,
	)

	private fun isPermissionGranted(source: String): Boolean {
		val ctx = getApplication<Application>()
		val perms = runtimePermissionsFor(source)
		if (perms.isEmpty()) {
			// Special grants (usage access, notification listener) live outside runtime permissions.
			return when (source) {
				"usagestats" -> UsageStatsCollector.hasUsageAccess(ctx)
				"notification" -> NotificationCollector.isListenerEnabled(ctx)
				"clipboard" -> true  // no permission needed; works only while foreground service runs
				else -> false
			}
		}
		return perms.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
	}

	companion object {
		private val SOURCE_ORDER = mapOf(
			"sms" to 0,
			"calllog" to 1,
			"contacts" to 2,
			"calendar" to 3,
			"notification" to 4,
			"clipboard" to 5,
			"usagestats" to 6,
			"photos" to 7,
			"files" to 8,
			"location" to 9,
		)

		fun labelFor(source: String): String = when (source) {
			"sms" -> "SMS"
			"calllog" -> "Call log"
			"contacts" -> "Contacts"
			"calendar" -> "Calendar"
			"notification" -> "Notifications"
			"clipboard" -> "Clipboard"
			"usagestats" -> "App usage"
			"photos" -> "Photos (metadata)"
			"files" -> "Files"
			"location" -> "Location"
			else -> source.replaceFirstChar { it.uppercase() }
		}

		fun runtimePermissionsFor(source: String): List<String> = when (source) {
			"sms" -> listOf(android.Manifest.permission.READ_SMS)
			"calllog" -> listOf(android.Manifest.permission.READ_CALL_LOG)
			"contacts" -> listOf(android.Manifest.permission.READ_CONTACTS)
			"calendar" -> listOf(android.Manifest.permission.READ_CALENDAR)
			"photos" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
				listOf(android.Manifest.permission.READ_MEDIA_IMAGES)
			else emptyList()
			"files" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
				listOf(
					android.Manifest.permission.READ_MEDIA_IMAGES,
					android.Manifest.permission.READ_MEDIA_VIDEO,
					android.Manifest.permission.READ_MEDIA_AUDIO,
				)
			else emptyList()
			"location" -> listOf(
				android.Manifest.permission.ACCESS_FINE_LOCATION,
				android.Manifest.permission.ACCESS_COARSE_LOCATION,
			)
			// Notification + UsageStats + Clipboard have no runtime permissions
			// (listener/special access grants, and clipboard needs foreground only).
			else -> emptyList()
		}
	}
}
