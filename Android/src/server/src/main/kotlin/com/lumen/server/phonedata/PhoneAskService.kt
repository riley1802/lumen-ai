package com.lumen.server.phonedata

import io.ktor.client.HttpClient
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/**
 * Streaming RAG chat service for phone data. Given a pre-built system prompt
 * (constructed from retrieved phone memories) and a user question, it opens a
 * streaming /api/chat call to Ollama and re-emits each raw JSON line for
 * direct forwarding to the caller.
 *
 * Marked `open` so unit tests can override [streamAnswer] with a canned Flow
 * without needing a MockEngine-backed HttpClient — the response format is
 * newline-delimited JSON which is awkward to mock at the transport layer.
 */
open class PhoneAskService(
	private val client: HttpClient,
	private val ollamaUrl: String,
) {
	private val logger = LoggerFactory.getLogger(PhoneAskService::class.java)
	private val json = Json { ignoreUnknownKeys = true }

	@Serializable
	private data class OllamaMessage(val role: String, val content: String)

	@Serializable
	private data class OllamaChatRequest(
		val model: String,
		val messages: List<OllamaMessage>,
		val stream: Boolean = true,
	)

	@Serializable
	private data class ErrorLine(val error: String)

	open fun streamAnswer(
		model: String,
		systemPrompt: String,
		userQuestion: String,
	): Flow<String> = flow {
		val request = OllamaChatRequest(
			model = model,
			messages = listOf(
				OllamaMessage("system", systemPrompt),
				OllamaMessage("user", userQuestion),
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
					if (line.isNotBlank()) emit(line)
				}
			}
		} catch (e: Exception) {
			logger.warn("phone ask stream failed", e)
			val payload = ErrorLine(error = "ollama unreachable: ${e.message ?: "unknown"}")
			emit(json.encodeToString(ErrorLine.serializer(), payload))
		}
	}
}
