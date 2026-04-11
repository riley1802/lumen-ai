package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncEngineTest {

	@Test
	fun `flushOnce sends pending events and deletes acked rows`() = runTest {
		val dao = FakeDao().apply {
			rows += pending("h1", "sms", 1)
			rows += pending("h2", "sms", 2)
		}
		val client = FakeClient(ack = SyncBatchAck(accepted = 2, duplicates = 0))
		val engine = SyncEngine(dao, client, pairingProvider = { PAIRED })

		val result = engine.flushOnce(batchSize = 100)

		assertEquals(2, result.acked)
		assertEquals(0, dao.rows.size)
		assertEquals(1, client.calls.size)
		assertEquals(2, client.calls.first().events.size)
	}

	@Test
	fun `flushOnce keeps rows when client throws`() = runTest {
		val dao = FakeDao().apply {
			rows += pending("h1", "sms", 1)
		}
		val client = FakeClient(throwOnPost = true)
		val engine = SyncEngine(dao, client, pairingProvider = { PAIRED })
		val result = engine.flushOnce(batchSize = 100)
		assertEquals(0, result.acked)
		assertTrue(result.error != null)
		assertEquals(1, dao.rows.size)
	}

	@Test
	fun `flushOnce no-ops when not paired`() = runTest {
		val dao = FakeDao().apply { rows += pending("h1", "sms", 1) }
		val client = FakeClient(ack = SyncBatchAck(0, 0))
		val engine = SyncEngine(dao, client, pairingProvider = { UNPAIRED })
		val result = engine.flushOnce(batchSize = 100)
		assertEquals(0, result.acked)
		assertEquals(1, dao.rows.size)
		assertEquals(0, client.calls.size)
	}

	private fun pending(hash: String, source: String, ts: Long) = PendingEventEntity(
		id = java.util.UUID.randomUUID().toString(),
		source = source,
		eventHash = hash,
		capturedAtEpochMs = ts,
		payloadJson = """{"body":"x"}""",
		attempts = 0,
		lastError = null,
	)

	private companion object {
		val PAIRED = PairingState("desk.ts.net", 8080, "tok", "dev1")
		val UNPAIRED = PairingState(null, 8080, null, null)
	}
}

private class FakeDao : PendingEventDao {
	val rows = mutableListOf<PendingEventEntity>()
	override suspend fun insertIgnore(event: PendingEventEntity) {
		if (rows.none { it.eventHash == event.eventHash }) rows += event
	}
	override suspend fun insertIgnoreAll(events: List<PendingEventEntity>) {
		events.forEach { insertIgnore(it) }
	}
	override suspend fun peek(limit: Int): List<PendingEventEntity> =
		rows.sortedBy { it.capturedAtEpochMs }.take(limit)
	override suspend fun deleteByIds(ids: List<String>) { rows.removeAll { it.id in ids } }
	override suspend fun pendingCount(): Int = rows.size
	override fun pendingCountFlow(): Flow<Int> = flowOf(rows.size)
}

private class FakeClient(
	private val ack: SyncBatchAck = SyncBatchAck(0, 0),
	private val throwOnPost: Boolean = false,
) : PhoneDataSyncClientLike {
	val calls = mutableListOf<SyncBatch>()
	override suspend fun postBatch(pairing: PairingState, batch: SyncBatch): SyncBatchAck {
		if (throwOnPost) throw SyncException("boom")
		calls += batch
		return ack
	}
	override suspend fun fetchStatus(pairing: PairingState) = SyncStatusResponse(emptyList())
}
