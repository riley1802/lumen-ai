package com.lumen.server.phonedata

import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneMemoryEnricherTest {

	@Test
	fun `processOnce embeds memory-worthy events and marks them processed`() = runTest {
		val repo = FakeEnricherPhoneEventRepository().apply {
			memoryWorthyOverride = listOf(
				StoredPhoneEvent("e1", "sms", "h1", mapOf("body" to "buy milk", "sender" to "Mom")),
				StoredPhoneEvent("e2", "notification", "h2", mapOf("text" to "Slack: standup at 10")),
			)
		}
		val memoryRepo = FakeMemoryRepository()
		val embed = FakeEmbedder()
		val enricher = PhoneMemoryEnricher(repo, memoryRepo, embed)

		enricher.processOnce(batchSize = 10)

		assertEquals(2, memoryRepo.stored.size)
		assertTrue(memoryRepo.stored.all { (_, vec) -> vec.size == 768 })
		assertTrue(memoryRepo.stored.first().first.sourceConversationId!!.startsWith("phone:"))
		assertEquals(listOf("e1", "e2").sorted(), repo.markedProcessed.sorted())
	}

	@Test
	fun `processOnce skips events whose embedder returns null and bumps attempts`() = runTest {
		val repo = FakeEnricherPhoneEventRepository().apply {
			memoryWorthyOverride = listOf(
				StoredPhoneEvent("e1", "sms", "h1", mapOf("body" to "hi")),
				StoredPhoneEvent("e2", "sms", "h2", mapOf("body" to "poison")),
			)
		}
		val memoryRepo = FakeMemoryRepository()
		val embed = FakeEmbedder(returnNullFor = setOf("poison"))
		val enricher = PhoneMemoryEnricher(repo, memoryRepo, embed)

		enricher.processOnce(batchSize = 10)

		assertEquals(1, memoryRepo.stored.size)
		assertEquals(listOf("e1"), repo.markedProcessed)
		assertEquals(listOf("e2"), repo.bumpedAttempts)
	}

	@Test
	fun `processOnce skips events whose embedder throws and bumps attempts`() = runTest {
		val repo = FakeEnricherPhoneEventRepository().apply {
			memoryWorthyOverride = listOf(
				StoredPhoneEvent("e1", "sms", "h1", mapOf("body" to "boom")),
			)
		}
		val memoryRepo = FakeMemoryRepository()
		val embed = FakeEmbedder(throwFor = setOf("boom"))
		val enricher = PhoneMemoryEnricher(repo, memoryRepo, embed)

		enricher.processOnce(batchSize = 10)

		assertEquals(0, memoryRepo.stored.size)
		assertEquals(listOf("e1"), repo.bumpedAttempts)
	}
}

private class FakeEnricherPhoneEventRepository : PhoneEventRepository {
	var memoryWorthyOverride: List<StoredPhoneEvent> = emptyList()
	val markedProcessed = mutableListOf<String>()
	val bumpedAttempts = mutableListOf<String>()
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>) =
		PhoneEventBatchAck(events.size, 0)
	override fun status(): List<PhoneSourceStatus> = emptyList()
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> {
		val out = memoryWorthyOverride
		memoryWorthyOverride = emptyList()
		return out
	}
	override fun markMemoryProcessed(ids: List<String>) { markedProcessed += ids }
	override fun bumpMemoryAttempts(ids: List<String>) { bumpedAttempts += ids }
	override fun listEvents(source: String?, beforeCapturedAtEpochMs: Long?, limit: Int): List<BrowsedPhoneEvent> = emptyList()
	override fun aggregateDaily(source: String?, sinceEpochMs: Long, untilEpochMs: Long): List<PhoneDailyBucket> = emptyList()
}

private class FakeMemoryRepository : MemoryRepository {
	val stored = mutableListOf<Pair<MemoryEntry, FloatArray>>()
	override suspend fun store(entry: MemoryEntry, embedding: FloatArray) {
		stored += entry to embedding
	}
	override suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int): List<MemoryEntry> =
		stored.map { it.first }
	override suspend fun getRelevantPhoneMemories(
		queryEmbedding: FloatArray,
		limit: Int,
		sourceFilter: String?,
	): List<MemoryEntry> = emptyList()
	override suspend fun listAll(): List<MemoryEntry> = stored.map { it.first }
	override suspend fun delete(id: String) { stored.removeAll { it.first.id == id } }
	override suspend fun deleteByConversation(conversationId: String) {}
}

private class FakeEmbedder(
	private val returnNullFor: Set<String> = emptySet(),
	private val throwFor: Set<String> = emptySet(),
) : PhoneMemoryEnricher.Embedder {
	override suspend fun embed(text: String): FloatArray? {
		if (throwFor.any { text.contains(it) }) error("boom")
		if (returnNullFor.any { text.contains(it) }) return null
		return FloatArray(768) { 0.1f }
	}
}
