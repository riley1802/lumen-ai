package com.lumen.server.phonedata

import com.lumen.server.service.EmbeddingService
import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import org.slf4j.LoggerFactory
import java.util.UUID

class PhoneMemoryEnricher(
	private val phoneRepo: PhoneEventRepository,
	private val memoryRepo: MemoryRepository,
	private val embedder: Embedder,
	private val tickMillis: Long = 30_000,
	private val defaultBatchSize: Int = 100,
) {
	private val logger = LoggerFactory.getLogger(PhoneMemoryEnricher::class.java)

	interface Embedder {
		suspend fun embed(text: String): FloatArray?
	}

	fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
		while (isActive) {
			runCatching { processOnce(defaultBatchSize) }
				.onFailure { logger.warn("phone memory enricher tick failed", it) }
			delay(tickMillis)
		}
	}

	suspend fun processOnce(batchSize: Int) {
		val rows = phoneRepo.claimUnprocessedMemoryWorthy(batchSize)
		if (rows.isEmpty()) return
		val processed = mutableListOf<String>()
		val failed = mutableListOf<String>()
		for (row in rows) {
			try {
				val text = extractText(row)
				if (text == null) {
					// Unprocessable shape — mark done so it is not retried forever
					processed += row.id
					continue
				}
				val vector = embedder.embed(text)
				if (vector == null) {
					failed += row.id
					continue
				}
				memoryRepo.store(
					entry = MemoryEntry(
						id = UUID.randomUUID().toString(),
						content = text,
						sourceConversationId = "phone:${row.source}:${row.id}",
						createdAt = Clock.System.now(),
					),
					embedding = vector,
				)
				processed += row.id
			} catch (t: Throwable) {
				logger.warn("failed to enrich phone event ${row.id}", t)
				failed += row.id
			}
		}
		phoneRepo.markMemoryProcessed(processed)
		phoneRepo.bumpMemoryAttempts(failed)
	}

	private fun extractText(row: StoredPhoneEvent): String? {
		val pickKey = when (row.source) {
			"sms" -> "body"
			"notification" -> "text"
			"calendar" -> "title"
			else -> return null
		}
		return row.payload[pickKey]?.takeIf { it.isNotBlank() }
	}
}

class EmbeddingServiceAdapter(private val service: EmbeddingService) : PhoneMemoryEnricher.Embedder {
	override suspend fun embed(text: String): FloatArray? = service.embed(text)
}
