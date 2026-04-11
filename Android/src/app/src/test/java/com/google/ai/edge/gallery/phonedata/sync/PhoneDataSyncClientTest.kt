package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhoneDataSyncClientTest {

	private val pairing = PairingState("desk.tailnet.ts.net", 8080, "tok", "dev1")

	@Test
	fun `postBatch sends events with bearer token and parses ack`() = runTest {
		var receivedAuth: String? = null
		var receivedDeviceId: String? = null
		val engine = MockEngine { req ->
			receivedAuth = req.headers[HttpHeaders.Authorization]
			receivedDeviceId = req.headers["X-Lumen-Device-Id"]
			respond(
				content = ByteReadChannel("""{"accepted":2,"duplicates":0,"rejected":[]}"""),
				status = HttpStatusCode.OK,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val client = PhoneDataSyncClient(buildKtor(engine))

		val ack = client.postBatch(
			pairing,
			batch = SyncBatch(
				events = listOf(
					WireEvent("id1", "sms", "h1", 1, mapOf("body" to "hi")),
					WireEvent("id2", "sms", "h2", 2, mapOf("body" to "yo")),
				),
			),
		)
		assertEquals(2, ack.accepted)
		assertEquals(0, ack.duplicates)
		assertEquals("Bearer tok", receivedAuth)
		assertEquals("dev1", receivedDeviceId)
	}

	@Test
	fun `fetchStatus returns parsed status`() = runTest {
		val engine = MockEngine { _ ->
			respond(
				content = ByteReadChannel("""{"sources":[{"source":"sms","count":3,"lastCapturedAtEpochMs":100,"lastIngestedAtEpochMs":200}]}"""),
				status = HttpStatusCode.OK,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val client = PhoneDataSyncClient(buildKtor(engine))

		val status = client.fetchStatus(pairing)
		assertEquals(1, status.sources.size)
		assertEquals(3, status.sources.first().count)
	}

	@Test
	fun `postBatch throws on 401`() = runTest {
		val engine = MockEngine { _ ->
			respond(
				content = ByteReadChannel("""{"error":"unauthorized"}"""),
				status = HttpStatusCode.Unauthorized,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val client = PhoneDataSyncClient(buildKtor(engine))
		val result = runCatching { client.postBatch(pairing, SyncBatch(emptyList())) }
		assertTrue(result.isFailure)
	}

	private fun buildKtor(engine: MockEngine) = HttpClient(engine) {
		install(ContentNegotiation) { json() }
	}
}
