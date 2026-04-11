package com.google.ai.edge.gallery.phonedata.sync

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PhoneDataExplorerClientTest {

	private val pairing = PairingState(host = "h", port = 1, token = "tok", deviceId = "dev")

	@Test
	fun `listEvents hits correct URL with bearer and device id`() = runTest {
		var capturedAuth: String? = null
		var capturedDevice: String? = null
		var capturedUrl: String? = null
		val http = httpWith("""{"events":[],"nextBeforeCapturedAtEpochMs":null}""") { req ->
			capturedAuth = req.headers["Authorization"]
			capturedDevice = req.headers["X-Lumen-Device-Id"]
			capturedUrl = req.url.toString()
		}
		val client = PhoneDataExplorerClient(http)
		client.listEvents(pairing, source = "sms", before = 123L, limit = 50)
		assertEquals("Bearer tok", capturedAuth)
		assertEquals("dev", capturedDevice)
		assertTrue(capturedUrl!!.contains("/api/phone/events"))
		assertTrue(capturedUrl!!.contains("source=sms"))
		assertTrue(capturedUrl!!.contains("before=123"))
		assertTrue(capturedUrl!!.contains("limit=50"))
	}

	@Test
	fun `aggregate parses buckets`() = runTest {
		val http = httpWith("""{"buckets":[{"source":"sms","dayEpochMs":1700000000000,"count":3}],"sinceEpochMs":1,"untilEpochMs":2}""")
		val client = PhoneDataExplorerClient(http)
		val resp = client.aggregate(pairing, days = 30, source = null)
		assertEquals(1, resp.buckets.size)
		assertEquals("sms", resp.buckets[0].source)
		assertEquals(3L, resp.buckets[0].count)
	}

	@Test
	fun `search parses hits`() = runTest {
		val http = httpWith("""{"hits":[{"memoryId":"m1","content":"hi","sourceConversationId":"phone:sms:u","createdAtEpochMs":1}],"query":"hi"}""")
		val client = PhoneDataExplorerClient(http)
		val resp = client.search(pairing, query = "hi", source = null, limit = 10)
		assertEquals(1, resp.hits.size)
		assertEquals("m1", resp.hits[0].memoryId)
	}

	@Test
	fun `ask returns a Flow of streamed lines`() = runTest {
		val streamBody = "{\"message\":{\"role\":\"assistant\",\"content\":\"hi\"},\"done\":false}\n" +
			"{\"message\":{\"role\":\"assistant\",\"content\":\"!\"},\"done\":true}\n"
		val http = httpWith(streamBody)
		val client = PhoneDataExplorerClient(http)
		val lines = client.ask(pairing, question = "q", source = null, model = "gemma3:4b").toList()
		assertEquals(2, lines.size)
		assertTrue(lines[0].contains("\"hi\""))
	}

	@Test
	fun `listEvents throws SyncException on 401`() = runTest {
		val http = httpWithStatus("""{"error":"unauthorized"}""", HttpStatusCode.Unauthorized)
		val client = PhoneDataExplorerClient(http)
		val ex = assertFailsWith<SyncException> {
			client.listEvents(pairing, source = null, before = null, limit = 50)
		}
		assertEquals(HttpStatusCode.Unauthorized, ex.status)
	}

	@Test
	fun `search throws SyncException on 500`() = runTest {
		val http = httpWithStatus("""{"error":"boom"}""", HttpStatusCode.InternalServerError)
		val client = PhoneDataExplorerClient(http)
		assertFailsWith<SyncException> {
			client.search(pairing, query = "x", source = null, limit = 10)
		}
	}

	private fun httpWith(
		body: String,
		capture: (io.ktor.client.request.HttpRequestData) -> Unit = {},
	): HttpClient {
		val engine = MockEngine { req ->
			capture(req)
			respond(
				content = ByteReadChannel(body),
				status = HttpStatusCode.OK,
				headers = headersOf("Content-Type", "application/json"),
			)
		}
		return HttpClient(engine) {
			install(ContentNegotiation) { json() }
		}
	}

	private fun httpWithStatus(body: String, status: HttpStatusCode): HttpClient {
		val engine = MockEngine { _ ->
			respond(
				content = ByteReadChannel(body),
				status = status,
				headers = headersOf("Content-Type", "application/json"),
			)
		}
		return HttpClient(engine) { install(ContentNegotiation) { json() } }
	}
}
