package com.lumen.server.service

import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

@Serializable
private data class EmbedRequest(
	val model: String,
	val input: String,
)

@Serializable
private data class EmbedResponse(
	val embeddings: List<List<Float>>? = null,
)

class EmbeddingService(
	private val client: HttpClient,
	private val ollamaUrl: String,
	private val embeddingModel: String,
) {
	private val logger = LoggerFactory.getLogger(EmbeddingService::class.java)
	private val json = Json { ignoreUnknownKeys = true }

	suspend fun embed(text: String): FloatArray? {
		return try {
			val response = client.post("$ollamaUrl/api/embed") {
				contentType(ContentType.Application.Json)
				setBody(json.encodeToString(EmbedRequest.serializer(), EmbedRequest(embeddingModel, text)))
			}

			if (response.status != HttpStatusCode.OK) {
				logger.error("Embedding request failed with status ${response.status}")
				return null
			}

			val body = json.decodeFromString<EmbedResponse>(response.bodyAsText())
			body.embeddings?.firstOrNull()?.toFloatArray()
		} catch (e: Exception) {
			logger.error("Failed to get embedding from Ollama", e)
			null
		}
	}
}
