package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class WireEvent(
	val id: String,
	val source: String,
	val eventHash: String,
	val capturedAtEpochMs: Long,
	val payload: Map<String, String>,
)

@Serializable
data class SyncBatch(val events: List<WireEvent>)

@Serializable
data class SyncBatchAck(
	val accepted: Int,
	val duplicates: Int,
	val rejected: List<SyncRejection> = emptyList(),
)

@Serializable
data class SyncRejection(val eventHash: String, val reason: String)

@Serializable
data class SyncSourceStatus(
	val source: String,
	val count: Long,
	val lastCapturedAtEpochMs: Long?,
	val lastIngestedAtEpochMs: Long?,
)

@Serializable
data class SyncStatusResponse(val sources: List<SyncSourceStatus>)

class SyncException(message: String, val status: HttpStatusCode? = null) : RuntimeException(message)

interface PhoneDataSyncClientLike {
	suspend fun postBatch(pairing: PairingState, batch: SyncBatch): SyncBatchAck
	suspend fun fetchStatus(pairing: PairingState): SyncStatusResponse
}

class PhoneDataSyncClient(private val http: HttpClient) : PhoneDataSyncClientLike {

	override suspend fun postBatch(pairing: PairingState, batch: SyncBatch): SyncBatchAck {
		require(pairing.isPaired) { "Not paired" }
		val resp: HttpResponse = http.post(eventsUrl(pairing)) {
			headers {
				append(HttpHeaders.Authorization, "Bearer ${pairing.token}")
				append("X-Lumen-Device-Id", pairing.deviceId.orEmpty())
			}
			contentType(ContentType.Application.Json)
			setBody(batch)
		}
		if (!resp.status.isSuccess()) throw SyncException("postBatch failed: ${resp.status}", resp.status)
		return resp.body()
	}

	override suspend fun fetchStatus(pairing: PairingState): SyncStatusResponse {
		require(pairing.isPaired) { "Not paired" }
		val resp: HttpResponse = http.get(statusUrl(pairing)) {
			headers { append(HttpHeaders.Authorization, "Bearer ${pairing.token}") }
		}
		if (!resp.status.isSuccess()) throw SyncException("fetchStatus failed: ${resp.status}", resp.status)
		return resp.body()
	}

	private fun eventsUrl(p: PairingState) = "http://${p.host}:${p.port}/api/phone/events"
	private fun statusUrl(p: PairingState) = "http://${p.host}:${p.port}/api/phone/status"
}

private fun HttpStatusCode.isSuccess(): Boolean = value in 200..299
