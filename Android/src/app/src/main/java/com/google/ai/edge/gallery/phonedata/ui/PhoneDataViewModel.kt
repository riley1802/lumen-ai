package com.google.ai.edge.gallery.phonedata.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import android.os.Build
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.collectors.NotificationCollector
import com.google.ai.edge.gallery.phonedata.collectors.UsageStatsCollector
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import com.google.ai.edge.gallery.phonedata.sync.BACKFILL_PROGRESS_ENQUEUED
import com.google.ai.edge.gallery.phonedata.sync.BackfillWorker
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataController
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataForegroundService
import com.google.ai.edge.gallery.phonedata.sync.SyncEngine
import com.google.ai.edge.gallery.phonedata.sync.SyncSourceStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BackfillProgress(val running: Boolean, val enqueued: Int)

data class SourceRow(
	val source: String,
	val label: String,
	val collectorState: CollectorState,
	val permissionGranted: Boolean,
	val pendingLocal: Int,
	val totalRemote: Long?,
	val lastIngestedEpochMs: Long?,
	val backfillRunning: Boolean = false,
	val backfillEnqueued: Int = 0,
)

data class PhoneDataUiState(
	val pairing: PairingState,
	val rows: List<SourceRow>,
	val recentEvents: List<PendingEventEntity>,
	val statusError: String?,
	val networkMode: String = "",
)

class PhoneDataViewModel(
	app: Application,
	private val pairingStore: PairingStore,
	private val collectors: Set<Collector>,
	private val dao: PendingEventDao,
	private val syncEngine: SyncEngine,
	private val controller: PhoneDataController,
) : AndroidViewModel(app) {

	private val workManager = WorkManager.getInstance(app)

	// Latest status snapshot from the server, keyed by source. Empty until the first
	// successful fetch; polling runs every 10 s while the ViewModel is alive.
	@Volatile private var statusByName: Map<String, SyncSourceStatus> = emptyMap()

	// Latest backfill progress per source, keyed by source name.
	@Volatile private var backfillProgress: Map<String, BackfillProgress> = emptyMap()

	private val _state = MutableStateFlow(initialState())
	val state: StateFlow<PhoneDataUiState> = _state.asStateFlow()

	init {
		refresh()
		startStatusPolling()
		startBackfillProgressObservers()
	}

	fun refresh() {
		viewModelScope.launch {
			val pairing = pairingStore.read()
			val pending = dao.peek(100)
			val rows = collectors.sortedBy { SOURCE_ORDER[it.source] ?: 999 }.map { c ->
				val prog = backfillProgress[c.source]
				SourceRow(
					source = c.source,
					label = labelFor(c.source),
					collectorState = c.state,
					permissionGranted = isPermissionGranted(c.source),
					pendingLocal = pending.count { it.source == c.source },
					totalRemote = statusByName[c.source]?.count,
					lastIngestedEpochMs = statusByName[c.source]?.lastIngestedAtEpochMs,
					backfillRunning = prog?.running == true,
					backfillEnqueued = prog?.enqueued ?: 0,
				)
			}
			_state.value = _state.value.copy(
				pairing = pairing,
				rows = rows,
				recentEvents = pending,
				statusError = null,
			)
		}
	}

	/**
	 * Polls the server's /api/phone/status every 10 s so each source row can show
	 * the "N on desktop" count and last-ingested timestamp. Silent failures — the
	 * SyncEngine handles dedupe-logging of transient errors.
	 */
	private fun startStatusPolling() {
		viewModelScope.launch {
			while (isActive) {
				val fresh = syncEngine.fetchStatus()
				if (fresh.isNotEmpty() || statusByName.isNotEmpty()) {
					statusByName = fresh
					refresh()
				}
				delay(10_000)
			}
		}
	}

	/**
	 * Observes the WorkManager LiveData for each source's unique backfill work and
	 * converts WorkInfo states (RUNNING/SUCCEEDED/FAILED) plus the worker's progress
	 * data into a per-source BackfillProgress snapshot. Triggers a UI refresh whenever
	 * something changes so the rows reflect backfill activity live.
	 */
	private fun startBackfillProgressObservers() {
		for (c in collectors) {
			val source = c.source
			viewModelScope.launch {
				workManager.getWorkInfosForUniqueWorkLiveData(BackfillWorker.uniqueName(source))
					.asFlow()
					.collect { infos ->
						val info = infos.firstOrNull() ?: return@collect
						val running = info.state == WorkInfo.State.RUNNING
						val enqueued = when {
							running -> info.progress.getInt(BACKFILL_PROGRESS_ENQUEUED, 0)
							info.state == WorkInfo.State.SUCCEEDED ->
								info.outputData.getInt(BACKFILL_PROGRESS_ENQUEUED, 0)
							info.state == WorkInfo.State.FAILED ->
								info.outputData.getInt(BACKFILL_PROGRESS_ENQUEUED, 0)
							else -> 0
						}
						backfillProgress = backfillProgress + (source to BackfillProgress(running, enqueued))
						refresh()
					}
			}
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
		// Kick the orchestrator so the right sync path starts immediately instead
		// of waiting for the next network-mode change.
		controller.onPairingChanged()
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
