package com.lumen.server.phonedata

import com.lumen.server.service.EmbeddingService
import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.Clock
import org.slf4j.LoggerFactory
import java.util.Collections
import java.util.UUID

class PhoneMemoryEnricher(
	private val phoneRepo: PhoneEventRepository,
	private val memoryRepo: MemoryRepository,
	private val embedder: Embedder,
	private val tickMillis: Long = 30_000,
	private val defaultBatchSize: Int = 100,
	// Bounded parallelism for the embed pipeline. Polite to Ollama and
	// any GPU-sharing neighbors; keeps failure blast radius small.
	private val concurrency: Int = 5,
) {
	private val logger = LoggerFactory.getLogger(PhoneMemoryEnricher::class.java)

	interface Embedder {
		suspend fun embed(text: String): FloatArray?
	}

	fun start(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
		while (isActive) {
			// Drain-hot-tail: if the tick processed a full batch, there is likely
			// more work, so loop immediately. Only delay when the queue is empty
			// (or when the tick errored out — avoid tight failure loops).
			val hadFullBatch = runCatching { processOnce(defaultBatchSize) }
				.onFailure { logger.warn("phone memory enricher tick failed", it) }
				.getOrDefault(false)
			if (!hadFullBatch) delay(tickMillis)
		}
	}

	/**
	 * @return true if the tick processed a full batch (hint that there's more work queued).
	 */
	suspend fun processOnce(batchSize: Int): Boolean {
		val rows = phoneRepo.claimUnprocessedMemoryWorthy(batchSize)
		if (rows.isEmpty()) return false

		val processed: MutableList<String> = Collections.synchronizedList(mutableListOf())
		val failed: MutableList<String> = Collections.synchronizedList(mutableListOf())
		val semaphore = Semaphore(concurrency)

		// supervisorScope: one failed child does not cancel siblings.
		// Each child wraps its own try/catch so per-row failures stay per-row.
		supervisorScope {
			rows.map { row ->
				async { semaphore.withPermit { processRow(row, processed, failed) } }
			}.awaitAll()
		}

		phoneRepo.markMemoryProcessed(processed.toList())
		phoneRepo.bumpMemoryAttempts(failed.toList())
		return rows.size >= batchSize
	}

	private suspend fun processRow(
		row: StoredPhoneEvent,
		processed: MutableList<String>,
		failed: MutableList<String>,
	) {
		try {
			val text = extractText(row)
			if (text == null) {
				// Unprocessable shape — mark done so it is not retried forever
				processed += row.id
				return
			}
			val vector = embedder.embed(text)
			if (vector == null) {
				failed += row.id
				return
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
		} catch (ce: CancellationException) {
			// Never swallow cooperative cancellation.
			throw ce
		} catch (t: Throwable) {
			logger.warn("failed to enrich phone event ${row.id}", t)
			failed += row.id
		}
	}

	private fun extractText(row: StoredPhoneEvent): String? {
		val text = when (row.source) {
			"sms" -> {
				val direction = row.payload["direction"].orEmpty()
				val address = row.payload["address"].orEmpty()
				val body = row.payload["body"].orEmpty()
				if (body.isBlank()) "" else "SMS ($direction) with $address: $body"
			}
			"notification" -> {
				val pkg = row.payload["package"].orEmpty()
				val title = row.payload["title"].orEmpty()
				val body = row.payload["text"].orEmpty()
				val parts = listOfNotNull(
					pkg.takeIf { it.isNotBlank() }?.let { "Notification from $it" },
					title.takeIf { it.isNotBlank() },
					body.takeIf { it.isNotBlank() },
				)
				if (parts.isEmpty()) "" else parts.joinToString(" — ")
			}
			"calendar" -> {
				val title = row.payload["title"].orEmpty()
				val desc = row.payload["description"].orEmpty()
				val loc = row.payload["location"].orEmpty()
				if (title.isBlank()) "" else listOfNotNull(
					"Calendar: $title",
					loc.takeIf { it.isNotBlank() }?.let { "at $it" },
					desc.takeIf { it.isNotBlank() },
				).joinToString(" — ")
			}
			"clipboard" -> row.payload["text"].orEmpty()
			"contacts" -> row.payload["displayName"]?.let { "Contact: $it" }.orEmpty()
			else -> return null
		}
		return text.takeIf { it.isNotBlank() }
	}
}

class EmbeddingServiceAdapter(private val service: EmbeddingService) : PhoneMemoryEnricher.Embedder {
	override suspend fun embed(text: String): FloatArray? = service.embed(text)
}
