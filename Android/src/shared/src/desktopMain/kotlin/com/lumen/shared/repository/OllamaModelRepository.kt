package com.lumen.shared.repository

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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private data class OllamaTagsResponse(val models: List<OllamaModelEntry>)

@Serializable
private data class OllamaModelEntry(
	val name: String,
	val size: Long = 0L,
)

@Serializable
private data class OllamaPullResponse(
	val status: String,
	val completed: Long? = null,
	val total: Long? = null,
)

class OllamaModelRepository(
	private val baseUrl: String = "http://localhost:11434",
	private val baseUrlProvider: (() -> String)? = null,
	httpEngine: HttpClientEngine? = null,
) : ModelRepository {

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

	override suspend fun listModels(): List<ModelInfo> {
		val response = client.get("${resolveBaseUrl()}/api/tags")
		val parsed = json.decodeFromString<OllamaTagsResponse>(response.bodyAsText())
		return parsed.models.map { entry ->
			ModelInfo(
				name = entry.name,
				sizeBytes = entry.size,
				isDownloaded = true,
			)
		}
	}

	override fun pullModel(name: String): Flow<PullProgress> = flow {
		client.preparePost("${resolveBaseUrl()}/api/pull") {
			contentType(ContentType.Application.Json)
			setBody("""{"name":"$name","stream":true}""")
		}.execute { response ->
			val channel = response.bodyAsChannel()
			while (!channel.isClosedForRead) {
				val line = channel.readUTF8Line() ?: break
				if (line.isBlank()) continue
				val chunk = json.decodeFromString<OllamaPullResponse>(line)
				when {
					chunk.status.startsWith("pulling") && chunk.total != null ->
						emit(PullProgress.Downloading(chunk.completed ?: 0L, chunk.total))
					chunk.status == "verifying sha256 digest" ->
						emit(PullProgress.Verifying)
					chunk.status == "success" -> {
						emit(PullProgress.Done)
						break
					}
				}
			}
		}
	}

	override suspend fun deleteModel(name: String) {
		client.delete("${resolveBaseUrl()}/api/delete") {
			contentType(ContentType.Application.Json)
			setBody("""{"name":"$name"}""")
		}
	}

	override suspend fun isModelReady(name: String): Boolean {
		return listModels().any { it.name == name }
	}
}
