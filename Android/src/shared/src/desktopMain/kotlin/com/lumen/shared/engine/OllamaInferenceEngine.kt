package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import io.ktor.client.*
import io.ktor.client.engine.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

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
	val message: OllamaMessage,
	val done: Boolean,
)

class OllamaInferenceEngine(
	private val baseUrl: String = "http://localhost:11434",
	private val baseUrlProvider: (() -> String)? = null,
	httpEngine: HttpClientEngine? = null,
) : InferenceEngine {

	private fun resolveBaseUrl(): String = baseUrlProvider?.invoke() ?: baseUrl

	private val client: HttpClient = if (httpEngine != null) {
		HttpClient(httpEngine).config {
			install(ContentNegotiation) { json(json) }
		}
	} else {
		HttpClient(CIO) {
			install(ContentNegotiation) { json(json) }
		}
	}

	override suspend fun chat(
		messages: List<ConversationMessage>,
		config: InferenceConfig,
	): Flow<String> = flow {
		val request = OllamaChatRequest(
			model = config.modelName,
			messages = messages.map {
				OllamaMessage(
					role = when (it.role) {
						MessageRole.USER -> "user"
						MessageRole.ASSISTANT -> "assistant"
						MessageRole.SYSTEM -> "system"
					},
					content = it.content,
				)
			},
			options = OllamaOptions(
				temperature = config.temperature,
				topK = config.topK,
				topP = config.topP,
				numPredict = config.maxTokens,
			),
		)

		client.preparePost("${resolveBaseUrl()}/api/chat") {
			contentType(ContentType.Application.Json)
			setBody(request)
		}.execute { response ->
			val channel = response.bodyAsChannel()
			while (!channel.isClosedForRead) {
				val line = channel.readUTF8Line() ?: break
				if (line.isBlank()) continue
				val chunk = json.decodeFromString<OllamaChatResponse>(line)
				emit(chunk.message.content)
				if (chunk.done) break
			}
		}
	}

	override suspend fun generateWithImage(
		prompt: String,
		image: ByteArray,
		config: InferenceConfig,
	): Flow<String> {
		val encoded = java.util.Base64.getEncoder().encodeToString(image)
		return flow {
			client.preparePost("${resolveBaseUrl()}/api/generate") {
				contentType(ContentType.Application.Json)
				setBody(
					"""{"model":"${config.modelName}","prompt":"$prompt","images":["$encoded"],"stream":true}"""
				)
			}.execute { response ->
				val channel = response.bodyAsChannel()
				while (!channel.isClosedForRead) {
					val line = channel.readUTF8Line() ?: break
					if (line.isBlank()) continue
					val obj = json.parseToJsonElement(line)
					val token = obj.toString()
						.substringAfter("\"response\":\"")
						.substringBefore("\"")
					if (token.isNotEmpty()) emit(token)
					if (line.contains("\"done\":true")) break
				}
			}
		}
	}

	override suspend fun transcribe(audio: ByteArray): String = ""

	override fun isReady(): Boolean = runBlocking {
		try {
			client.get("${resolveBaseUrl()}/api/tags")
			true
		} catch (_: Exception) {
			false
		}
	}
}
