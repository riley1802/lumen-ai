package com.lumen.server.service

import com.lumen.shared.data.MemoryEntry
import com.lumen.server.db.PostgresMemoryRepository
import com.lumen.shared.repository.MemoryRepository
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.util.UUID

@Serializable
private data class OllamaGenerateRequest(
	val model: String,
	val prompt: String,
	val stream: Boolean = false,
)

@Serializable
private data class OllamaGenerateResponse(
	val response: String = "",
)

class MemoryExtractionService(
	private val client: HttpClient,
	private val ollamaUrl: String,
	private val extractionModel: String,
	private val memoryRepository: MemoryRepository,
	private val embeddingService: EmbeddingService,
) {
	private val logger = LoggerFactory.getLogger(MemoryExtractionService::class.java)
	private val json = Json { ignoreUnknownKeys = true }
	private val scope = CoroutineScope(Dispatchers.IO)

	/**
	 * Asynchronously extracts memories from a conversation exchange.
	 * Non-blocking — errors are logged but don't affect the caller.
	 */
	fun extractAsync(
		conversationId: String,
		userMessage: String,
		assistantMessage: String,
	) {
		scope.launch {
			try {
				extract(conversationId, userMessage, assistantMessage)
			} catch (e: Exception) {
				logger.error("Memory extraction failed", e)
			}
		}
	}

	private suspend fun extract(
		conversationId: String,
		userMessage: String,
		assistantMessage: String,
	) {
		val prompt = """Extract factual information about the user from this conversation exchange. Return a JSON array of short factual statements. Only extract: personal preferences, facts about their life/work, projects they're working on, goals, technical setup details. Return an empty array [] if nothing notable. Do NOT extract: greetings, conversational filler, or things the assistant said about itself.

Respond with ONLY a JSON array, no other text.

User said: $userMessage
Assistant said: $assistantMessage"""

		val request = OllamaGenerateRequest(
			model = extractionModel,
			prompt = prompt,
			stream = false,
		)

		val response = try {
			client.post("$ollamaUrl/api/generate") {
				contentType(ContentType.Application.Json)
				setBody(json.encodeToString(OllamaGenerateRequest.serializer(), request))
			}
		} catch (e: Exception) {
			logger.error("Failed to call Ollama for memory extraction", e)
			return
		}

		if (response.status != HttpStatusCode.OK) {
			logger.error("Memory extraction request failed with status ${response.status}")
			return
		}

		val body = json.decodeFromString<OllamaGenerateResponse>(response.bodyAsText())
		val facts = parseFacts(body.response)

		if (facts.isEmpty()) {
			logger.debug("No facts extracted from conversation $conversationId")
			return
		}

		logger.info("Extracted ${facts.size} facts from conversation $conversationId")

		for (fact in facts) {
			try {
				storeFact(fact, conversationId)
			} catch (e: Exception) {
				logger.error("Failed to store fact: $fact", e)
			}
		}
	}

	private fun parseFacts(response: String): List<String> {
		return try {
			// Find the JSON array in the response (might have surrounding text)
			val trimmed = response.trim()
			val start = trimmed.indexOf('[')
			val end = trimmed.lastIndexOf(']')
			if (start == -1 || end == -1 || end <= start) return emptyList()

			val jsonArray = trimmed.substring(start, end + 1)
			json.decodeFromString<List<String>>(jsonArray)
		} catch (e: Exception) {
			logger.warn("Failed to parse facts from LLM response: ${response.take(200)}", e)
			emptyList()
		}
	}

	private suspend fun storeFact(fact: String, conversationId: String) {
		val embedding = embeddingService.embed(fact) ?: return

		// Check for duplicates — if a very similar memory exists (cosine distance < 0.1), skip it
		val existing = memoryRepository.getRelevant(embedding, limit = 1)
		if (existing.isNotEmpty() && memoryRepository is PostgresMemoryRepository) {
			val distance = (memoryRepository as PostgresMemoryRepository)
				.cosineSimilarity(embedding, existing.first().id)
			if (distance != null && distance < 0.1f) {
				logger.debug("Skipping duplicate memory: $fact")
				return
			}
		}

		val entry = MemoryEntry(
			id = UUID.randomUUID().toString(),
			content = fact,
			sourceConversationId = conversationId,
			createdAt = Clock.System.now(),
		)

		memoryRepository.store(entry, embedding)
		logger.info("Stored new memory: $fact")
	}
}
