package com.lumen.desktop.ui.phoneexplorer

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable

@Serializable
data class DBucket(val source: String, val dayEpochMs: Long, val count: Long)

@Serializable
data class DAggregateResponse(
	val buckets: List<DBucket>,
	val sinceEpochMs: Long,
	val untilEpochMs: Long,
)

@Serializable
data class DEventDto(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val ingestedAtEpochMs: Long,
	val memoryProcessed: Boolean,
	val payload: Map<String, String>,
)

@Serializable
data class DEventsPage(
	val events: List<DEventDto>,
	val nextBeforeCapturedAtEpochMs: Long? = null,
)

@Serializable
data class DSearchRequest(
	val query: String,
	val source: String? = null,
	val limit: Int = 20,
)

@Serializable
data class DSearchHit(
	val memoryId: String,
	val content: String,
	val sourceConversationId: String,
	val createdAtEpochMs: Long,
)

@Serializable
data class DSearchResponse(val hits: List<DSearchHit>, val query: String)

@Serializable
data class DAskRequest(
	val question: String,
	val model: String = "gemma3:4b",
	val source: String? = null,
	val memoryLimit: Int = 10,
)

class PhoneExplorerHttpClient(private val pairing: PhoneExplorerPairing) {
	private val http = HttpClient(CIO) {
		install(ContentNegotiation) { json() }
	}

	private fun base(path: String) = "http://${pairing.host}:${pairing.port}$path"

	private fun HttpRequestBuilder.authed() {
		headers { append(HttpHeaders.Authorization, "Bearer ${pairing.token}") }
	}

	suspend fun aggregate(days: Int, source: String?): DAggregateResponse {
		val url = base("/api/phone/aggregate?days=$days") + (if (source != null) "&source=$source" else "")
		val resp: HttpResponse = http.get(url) { authed() }
		return resp.body()
	}

	suspend fun list(source: String?, before: Long?, limit: Int = 100): DEventsPage {
		val sb = StringBuilder(base("/api/phone/events?limit=$limit"))
		if (source != null) sb.append("&source=$source")
		if (before != null) sb.append("&before=$before")
		val resp: HttpResponse = http.get(sb.toString()) { authed() }
		return resp.body()
	}

	suspend fun search(query: String, source: String? = null, limit: Int = 30): DSearchResponse {
		val resp: HttpResponse = http.post(base("/api/phone/search")) {
			authed()
			contentType(ContentType.Application.Json)
			setBody(DSearchRequest(query, source, limit))
		}
		return resp.body()
	}

	fun ask(question: String, source: String? = null, model: String = "gemma3:4b"): Flow<String> = flow {
		val resp: HttpResponse = http.post(base("/api/phone/ask")) {
			authed()
			contentType(ContentType.Application.Json)
			setBody(DAskRequest(question, model, source))
		}
		val channel = resp.bodyAsChannel()
		while (!channel.isClosedForRead) {
			val line = channel.readUTF8Line() ?: break
			if (line.isNotBlank()) emit(line)
		}
	}
}
