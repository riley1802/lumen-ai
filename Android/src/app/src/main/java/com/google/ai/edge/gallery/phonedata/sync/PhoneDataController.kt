package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import android.util.Log
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

private const val TAG = "PhoneDataCtrl"

/**
 * Orchestrates which sync path is active based on the current network mode.
 *
 * - WIFI    → [PhoneDataForegroundService] runs, draining outbox every 250 ms.
 *             Periodic worker is cancelled (it would be wasteful; the service handles it).
 * - CELLULAR → foreground service is stopped (battery), [PhoneDataPeriodicWorker] is
 *             scheduled (15 min cadence + expedited on queue pressure).
 * - OFFLINE  → both are stopped; work stays in the outbox until connectivity returns.
 *
 * Controller is a process-wide singleton started once from [GalleryApplication]. It
 * only toggles based on network mode and pairing state — it does not run its own
 * sync loop. Only start if a pairing is present, otherwise nothing to send to.
 */
class PhoneDataController(
	private val context: Context,
	private val networkMode: NetworkModeController,
	private val pairingStore: PairingStore,
) {

	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
	private var job: Job? = null
	@Volatile private var currentMode: NetworkMode = NetworkMode.OFFLINE

	fun start() {
		if (job != null) return
		networkMode.start()
		job = scope.launch {
			// StateFlow already dedupes consecutive equal emissions.
			networkMode.mode.collect { mode ->
				currentMode = mode
				applyMode(mode)
			}
		}
	}

	fun stop() {
		job?.cancel()
		job = null
		networkMode.stop()
		PhoneDataForegroundService.stop(context)
		PhoneDataPeriodicWorker.cancel(context)
	}

	private fun applyMode(mode: NetworkMode) {
		if (!pairingStore.read().isPaired) {
			Log.i(TAG, "applyMode skipped: not paired (mode=$mode)")
			PhoneDataForegroundService.stop(context)
			PhoneDataPeriodicWorker.cancel(context)
			return
		}
		Log.i(TAG, "applyMode mode=$mode")
		when (mode) {
			NetworkMode.WIFI -> {
				PhoneDataForegroundService.start(context)
				PhoneDataPeriodicWorker.cancel(context)
			}
			NetworkMode.CELLULAR -> {
				PhoneDataForegroundService.stop(context)
				PhoneDataPeriodicWorker.schedule(context)
			}
			NetworkMode.OFFLINE -> {
				PhoneDataForegroundService.stop(context)
				PhoneDataPeriodicWorker.cancel(context)
			}
		}
	}

	/** Re-apply the current mode — call this after pairing changes. */
	fun onPairingChanged() {
		applyMode(currentMode)
	}
}
