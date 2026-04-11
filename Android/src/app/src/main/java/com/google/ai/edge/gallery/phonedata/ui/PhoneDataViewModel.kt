package com.google.ai.edge.gallery.phonedata.ui

import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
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
			val rows = collectors.map { c ->
				SourceRow(
					source = c.source,
					label = c.source.replaceFirstChar { it.uppercase() },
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
		val perm = when (source) {
			"sms" -> android.Manifest.permission.READ_SMS
			else -> return false
		}
		return ContextCompat.checkSelfPermission(getApplication(), perm) == PackageManager.PERMISSION_GRANTED
	}
}
