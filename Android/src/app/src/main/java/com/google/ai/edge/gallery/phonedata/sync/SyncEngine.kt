package com.google.ai.edge.gallery.phonedata.sync

import android.util.Log
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import kotlinx.serialization.json.Json

private const val TAG = "PhoneDataSync"

data class FlushResult(val acked: Int, val pending: Int, val error: Throwable?)

class SyncEngine(
	private val dao: PendingEventDao,
	private val client: PhoneDataSyncClientLike,
	private val pairingProvider: () -> PairingState,
) {
	private val json = Json { ignoreUnknownKeys = true }
	private var loggedUnpaired = false
	private var lastLoggedErrorClass: String? = null
	private var lastLoggedStatusErrorClass: String? = null

	/**
	 * Fetches per-source counts from the server. Returns an empty map on any failure
	 * (not paired, transport error, 5xx). Only logs the first failure of each exception
	 * class so polling doesn't spam logcat when the desktop is briefly unreachable.
	 */
	suspend fun fetchStatus(): Map<String, SyncSourceStatus> {
		val pairing = pairingProvider()
		if (!pairing.isPaired) return emptyMap()
		return try {
			val resp = client.fetchStatus(pairing)
			lastLoggedStatusErrorClass = null
			resp.sources.associateBy { it.source }
		} catch (t: Throwable) {
			val cls = t.javaClass.name
			if (cls != lastLoggedStatusErrorClass) {
				Log.w(TAG, "fetchStatus failed: ${t.message}")
				lastLoggedStatusErrorClass = cls
			}
			emptyMap()
		}
	}

	suspend fun flushOnce(batchSize: Int): FlushResult {
		val pairing = pairingProvider()
		if (!pairing.isPaired) {
			if (!loggedUnpaired) {
				Log.w(TAG, "flushOnce skipped: pairing not set (host=${pairing.host}, port=${pairing.port}, tokenSet=${!pairing.token.isNullOrBlank()})")
				loggedUnpaired = true
			}
			return FlushResult(acked = 0, pending = dao.pendingCount(), error = null)
		}
		val rows = dao.peek(batchSize)
		if (rows.isEmpty()) return FlushResult(acked = 0, pending = 0, error = null)

		val batch = SyncBatch(
			events = rows.map { it.toWire() },
		)
		return try {
			Log.d(TAG, "flushOnce posting ${rows.size} events to ${pairing.host}:${pairing.port}")
			val ack = client.postBatch(pairing, batch)
			Log.d(TAG, "flushOnce ack accepted=${ack.accepted} duplicates=${ack.duplicates}")
			val ackedIds = rows.map { it.id }
			dao.deleteByIds(ackedIds)
			lastLoggedErrorClass = null
			FlushResult(acked = ack.accepted + ack.duplicates, pending = dao.pendingCount(), error = null)
		} catch (t: Throwable) {
			val cls = t.javaClass.name
			if (cls != lastLoggedErrorClass) {
				Log.e(TAG, "flushOnce failed posting ${rows.size} events to ${pairing.host}:${pairing.port}", t)
				lastLoggedErrorClass = cls
			}
			FlushResult(acked = 0, pending = dao.pendingCount(), error = t)
		}
	}

	private fun PendingEventEntity.toWire(): WireEvent = WireEvent(
		id = id,
		source = source,
		eventHash = eventHash,
		capturedAtEpochMs = capturedAtEpochMs,
		payload = json.decodeFromString<Map<String, String>>(payloadJson),
	)
}
