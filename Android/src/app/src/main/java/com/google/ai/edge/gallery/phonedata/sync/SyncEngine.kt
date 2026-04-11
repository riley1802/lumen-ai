package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import kotlinx.serialization.json.Json

data class FlushResult(val acked: Int, val pending: Int, val error: Throwable?)

class SyncEngine(
	private val dao: PendingEventDao,
	private val client: PhoneDataSyncClientLike,
	private val pairingProvider: () -> PairingState,
) {
	private val json = Json { ignoreUnknownKeys = true }

	suspend fun flushOnce(batchSize: Int): FlushResult {
		val pairing = pairingProvider()
		if (!pairing.isPaired) {
			return FlushResult(acked = 0, pending = dao.pendingCount(), error = null)
		}
		val rows = dao.peek(batchSize)
		if (rows.isEmpty()) return FlushResult(acked = 0, pending = 0, error = null)

		val batch = SyncBatch(
			events = rows.map { it.toWire() },
		)
		return try {
			val ack = client.postBatch(pairing, batch)
			val ackedIds = rows.map { it.id }
			dao.deleteByIds(ackedIds)
			FlushResult(acked = ack.accepted + ack.duplicates, pending = dao.pendingCount(), error = null)
		} catch (t: Throwable) {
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
