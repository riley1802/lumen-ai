package com.lumen.server.service

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.data.MessageRole
import com.lumen.shared.repository.ConversationRepository
import com.lumen.shared.repository.MemoryRepository
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

@Serializable
private data class OllamaMessage(val role: String, val content: String)

@Serializable
private data class OllamaChatRequest(
	val model: String,
	val messages: List<OllamaMessage>,
	val stream: Boolean = true,
	val options: OllamaOptions? = null,
)

@Serializable
private data class OllamaOptions(
	val temperature: Float? = null,
	@SerialName("top_k") val topK: Int? = null,
	@SerialName("top_p") val topP: Float? = null,
	@SerialName("num_predict") val numPredict: Int? = null,
)

@Serializable
private data class OllamaChatResponse(
	val message: OllamaMessage? = null,
	val done: Boolean = false,
)

private const val BASE_SYSTEM_PROMPT = """You are Lumen, a helpful AI assistant running locally on the user's device. You are private, fast, and helpful. You have access to memories from past conversations which are provided below when relevant. Use them naturally without explicitly calling attention to them."""

class ChatService(
	private val client: HttpClient,
	private val ollamaUrl: String,
	private val conversationRepository: ConversationRepository,
	private val memoryRepository: MemoryRepository,
	private val embeddingService: EmbeddingService,
) {
	private val logger = LoggerFactory.getLogger(ChatService::class.java)
	private val json = Json { ignoreUnknownKeys = true }

	/**
	 * Streams chat tokens from Ollama, injecting relevant memories into the system prompt.
	 * Returns a Flow of raw Ollama JSON response lines for direct forwarding to the client.
	 */
	fun chat(
		conversationId: String,
		model: String,
		config: InferenceConfig,
	): Flow<String> = flow {
		// Fetch conversation history (capped at 50 messages)
		val history = conversationRepository.getMessages(conversationId).takeLast(50)

		// Get the latest user message for memory retrieval
		val lastUserMessage = history.lastOrNull { it.role == MessageRole.USER }

		// Fetch relevant memories
		val memories = if (lastUserMessage != null) {
			fetchRelevantMemories(lastUserMessage.content)
		} else {
			emptyList()
		}

		// Build system prompt with memories
		val systemPrompt = buildSystemPrompt(memories)

		// Build Ollama request
		val messages = mutableListOf<OllamaMessage>()
		messages.add(OllamaMessage("system", systemPrompt))
		messages.addAll(history.map { msg ->
			OllamaMessage(
				role = when (msg.role) {
					MessageRole.USER -> "user"
					MessageRole.ASSISTANT -> "assistant"
					MessageRole.SYSTEM -> "system"
				},
				content = msg.content,
			)
		})

		val request = OllamaChatRequest(
			model = model,
			messages = messages,
			options = OllamaOptions(
				temperature = config.temperature,
				topK = config.topK,
				topP = config.topP,
				numPredict = config.maxTokens,
			),
		)

		try {
			client.preparePost("$ollamaUrl/api/chat") {
				contentType(ContentType.Application.Json)
				setBody(json.encodeToString(OllamaChatRequest.serializer(), request))
			}.execute { response ->
				val channel = response.bodyAsChannel()
				while (!channel.isClosedForRead) {
					val line = channel.readUTF8Line() ?: break
					if (line.isBlank()) continue
					emit(line)
				}
			}
		} catch (e: Exception) {
			logger.error("Failed to stream from Ollama", e)
			val errorJson = """{"error": "Failed to connect to Ollama: ${e.message?.replace("\"", "\\\"")}"}"""
			emit(errorJson)
		}
	}

	/**
	 * Extracts the full assistant response text from a collected list of Ollama JSON lines.
	 */
	fun extractResponseText(lines: List<String>): String {
		return lines.mapNotNull { line ->
			try {
				val chunk = json.decodeFromString<OllamaChatResponse>(line)
				chunk.message?.content
			} catch (_: Exception) {
				null
			}
		}.joinToString("")
	}

	private suspend fun fetchRelevantMemories(userMessage: String): List<MemoryEntry> {
		return try {
			val embedding = embeddingService.embed(userMessage) ?: return emptyList()
			memoryRepository.getRelevant(embedding, limit = 10)
		} catch (e: Exception) {
			logger.error("Failed to fetch relevant memories", e)
			emptyList()
		}
	}

	private fun buildSystemPrompt(memories: List<MemoryEntry>): String {
		if (memories.isEmpty()) return BASE_SYSTEM_PROMPT

		val memoriesSection = memories.joinToString("\n") { "- ${it.content}" }
		return """$BASE_SYSTEM_PROMPT

## Memories
$memoriesSection"""
	}
}
