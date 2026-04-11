package com.lumen.server.phonedata

import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.assertEquals

private const val TEST_TOKEN = "test-bearer"

class PhoneRoutesTest {

	@Test
	fun `POST events with valid token returns ack and stores events`() = testApplication {
		val fakeRepo = FakePhoneEventRepository()
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { fakeRepo } }) }
			install(ContentNegotiation) { json(Json { encodeDefaults = true }) }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient {
			install(ClientContentNegotiation) { json() }
		}

		val batch = PhoneEventBatch(
			events = listOf(
				PhoneEventDto("id1", "sms", "h1", 1_000, mapOf("body" to "hi")),
				PhoneEventDto("id2", "sms", "h2", 2_000, mapOf("body" to "yo")),
			),
		)
		val resp = client.post("/api/phone/events") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(batch)
		}
		assertEquals(HttpStatusCode.OK, resp.status)
		val ack: PhoneEventBatchAck = resp.body()
		assertEquals(2, ack.accepted)
		assertEquals(0, ack.duplicates)
		assertEquals(2, fakeRepo.upserted.sumOf { it.size })
	}

	@Test
	fun `POST events without token returns 401`() = testApplication {
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { FakePhoneEventRepository() } }) }
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val resp = createClient { install(ClientContentNegotiation) { json() } }
			.post("/api/phone/events") {
				contentType(ContentType.Application.Json)
				setBody(PhoneEventBatch(emptyList()))
			}
		assertEquals(HttpStatusCode.Unauthorized, resp.status)
	}

	@Test
	fun `GET status returns per-source rows`() = testApplication {
		val fakeRepo = FakePhoneEventRepository().apply {
			statusOverride = listOf(
				PhoneSourceStatus("sms", 5, 100, 200),
				PhoneSourceStatus("notification", 3, null, null),
			)
		}
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { fakeRepo } }) }
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val resp = createClient { install(ClientContentNegotiation) { json() } }
			.get("/api/phone/status") {
				headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			}
		assertEquals(HttpStatusCode.OK, resp.status)
		val status: PhoneStatusResponse = resp.body()
		assertEquals(2, status.sources.size)
		assertEquals(5, status.sources.first { it.source == "sms" }.count)
	}
}

class FakePhoneEventRepository : PhoneEventRepository {
	val upserted = mutableListOf<List<PhoneEventDto>>()
	var statusOverride: List<PhoneSourceStatus> = emptyList()
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck {
		upserted += events
		return PhoneEventBatchAck(accepted = events.size, duplicates = 0)
	}
	override fun status(): List<PhoneSourceStatus> = statusOverride
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> = emptyList()
	override fun markMemoryProcessed(ids: List<String>) {}
	override fun bumpMemoryAttempts(ids: List<String>) {}
	override fun listEvents(source: String?, beforeCapturedAtEpochMs: Long?, limit: Int): List<BrowsedPhoneEvent> = emptyList()
	override fun aggregateDaily(source: String?, sinceEpochMs: Long, untilEpochMs: Long): List<PhoneDailyBucket> = emptyList()
}
