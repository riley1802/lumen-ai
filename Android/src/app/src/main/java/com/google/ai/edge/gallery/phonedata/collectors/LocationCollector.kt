package com.google.ai.edge.gallery.phonedata.collectors

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Uses the stock AOSP LocationManager — no Google Play Services dependency. Android
 * does not expose historical location fixes, so backfill() is empty. observe()
 * requests periodic updates from the fused/gps/network provider until cancelled.
 *
 * Updates are rate-limited to ~60s minimum interval and 25m minimum displacement
 * so we are not burning battery on jitter.
 */
class LocationCollector(private val context: Context) : Collector {

	override val source: String = "location"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = emptyFlow()

	override fun observe(): Flow<RawEvent> = callbackFlow {
		val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
		if (manager == null) {
			state = CollectorState.ERROR
			close()
			return@callbackFlow
		}
		val listener = object : LocationListener {
			override fun onLocationChanged(location: Location) {
				trySend(locationToEvent(location))
			}
			override fun onProviderDisabled(provider: String) { /* no-op */ }
			override fun onProviderEnabled(provider: String) { /* no-op */ }
			@Deprecated("legacy callback")
			override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) { /* no-op */ }
		}
		// Request updates from any enabled provider we can get. GPS and NETWORK
		// are both usable; Android routes to the best one available.
		val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
			.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
		if (providers.isEmpty()) {
			state = CollectorState.PAUSED_PERMISSION
			close()
			return@callbackFlow
		}
		val mainLooper = Looper.getMainLooper()
		try {
			for (provider in providers) {
				manager.requestLocationUpdates(provider, MIN_INTERVAL_MS, MIN_DISPLACEMENT_M, listener, mainLooper)
			}
		} catch (e: SecurityException) {
			state = CollectorState.PAUSED_PERMISSION
			close()
			return@callbackFlow
		}
		awaitClose {
			Handler(mainLooper).post { manager.removeUpdates(listener) }
		}
	}

	private fun locationToEvent(location: Location): RawEvent {
		val time = if (location.time > 0) location.time else System.currentTimeMillis()
		return RawEvent(
			source = source,
			naturalId = "${location.provider}:$time",
			capturedAtEpochMs = time,
			payload = mapOf(
				"provider" to (location.provider ?: "unknown"),
				"latitude" to location.latitude.toString(),
				"longitude" to location.longitude.toString(),
				"accuracyM" to location.accuracy.toString(),
				"altitudeM" to (if (location.hasAltitude()) location.altitude.toString() else ""),
				"speedMps" to (if (location.hasSpeed()) location.speed.toString() else ""),
				"bearingDeg" to (if (location.hasBearing()) location.bearing.toString() else ""),
			),
		)
	}

	companion object {
		private const val MIN_INTERVAL_MS = 60_000L
		private const val MIN_DISPLACEMENT_M = 25f
	}
}
