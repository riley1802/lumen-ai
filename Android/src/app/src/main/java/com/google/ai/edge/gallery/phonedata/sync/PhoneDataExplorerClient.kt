package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable

@Serializable
data class ExplorerEventDto(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val ingestedAtEpochMs: Long,
	val memoryProcessed: Boolean,
	val payload: Map<String, String>,
)

@Serializable
data class ExplorerEventsPage(
	val events: List<ExplorerEventDto>,
	val nextBeforeCapturedAtEpochMs: Long? = null,
)

@Serializable
data class ExplorerBucket(val source: String, val dayEpochMs: Long, val count: Long)

@Serializable
data class ExplorerAggregateResponse(
	val buckets: List<ExplorerBucket>,
	val sinceEpochMs: Long,
	val untilEpochMs: Long,
)

@Serializable
data class ExplorerSearchRequest(val query: String, val source: String? = null, val limit: Int = 20)

@Serializable
data class ExplorerSearchHit(
	val memoryId: String,
	val content: String,
	val sourceConversationId: String,
	val createdAtEpochMs: Long,
)

@Serializable
data class ExplorerSearchResponse(val hits: List<ExplorerSearchHit>, val query: String)

@Serializable
data class ExplorerAskRequest(
	val question: String,
	val model: String = "gemma3:4b",
	val source: String? = null,
	val memoryLimit: Int = 10,
)

interface PhoneDataExplorerClientLike {
	suspend fun listEvents(pairing: PairingState, source: String?, before: Long?, limit: Int): ExplorerEventsPage
	suspend fun aggregate(pairing: PairingState, days: Int, source: String?): ExplorerAggregateResponse
	suspend fun search(pairing: PairingState, query: String, source: String?, limit: Int): ExplorerSearchResponse
	fun ask(pairing: PairingState, question: String, source: String?, model: String): Flow<String>
}

class PhoneDataExplorerClient(private val http: HttpClient) : PhoneDataExplorerClientLike {

	override suspend fun listEvents(
		pairing: PairingState,
		source: String?,
		before: Long?,
		limit: Int,
	): ExplorerEventsPage {
		require(pairing.isPaired) { "Not paired" }
		val sb = StringBuilder("http://${pairing.host}:${pairing.port}/api/phone/events?limit=$limit")
		if (source != null) sb.append("&source=$source")
		if (before != null) sb.append("&before=$before")
		val resp: HttpResponse = http.get(sb.toString()) { authed(pairing) }
		if (!resp.status.isSuccess()) throw SyncException("listEvents failed: ${resp.status}", resp.status)
		return resp.body()
	}

	override suspend fun aggregate(pairing: PairingState, days: Int, source: String?): ExplorerAggregateResponse {
		require(pairing.isPaired) { "Not paired" }
		val sb = StringBuilder("http://${pairing.host}:${pairing.port}/api/phone/aggregate?days=$days")
		if (source != null) sb.append("&source=$source")
		val resp: HttpResponse = http.get(sb.toString()) { authed(pairing) }
		if (!resp.status.isSuccess()) throw SyncException("aggregate failed: ${resp.status}", resp.status)
		return resp.body()
	}

	override suspend fun search(pairing: PairingState, query: String, source: String?, limit: Int): ExplorerSearchResponse {
		require(pairing.isPaired) { "Not paired" }
		val resp: HttpResponse = http.post("http://${pairing.host}:${pairing.port}/api/phone/search") {
			authed(pairing)
			contentType(ContentType.Application.Json)
			setBody(ExplorerSearchRequest(query, source, limit))
		}
		if (!resp.status.isSuccess()) throw SyncException("search failed: ${resp.status}", resp.status)
		return resp.body()
	}

	override fun ask(pairing: PairingState, question: String, source: String?, model: String): Flow<String> = flow {
		require(pairing.isPaired) { "Not paired" }
		val resp: HttpResponse = http.post("http://${pairing.host}:${pairing.port}/api/phone/ask") {
			authed(pairing)
			contentType(ContentType.Application.Json)
			setBody(ExplorerAskRequest(question = question, model = model, source = source))
		}
		if (!resp.status.isSuccess()) throw SyncException("ask failed: ${resp.status}", resp.status)
		val channel = resp.bodyAsChannel()
		while (!channel.isClosedForRead) {
			val line = channel.readUTF8Line() ?: break
			if (line.isNotBlank()) emit(line)
		}
	}

	private fun HttpRequestBuilder.authed(pairing: PairingState) {
		headers {
			append(HttpHeaders.Authorization, "Bearer ${pairing.token}")
			append("X-Lumen-Device-Id", pairing.deviceId.orEmpty())
		}
	}
}

private fun HttpStatusCode.isSuccess(): Boolean = value in 200..299
