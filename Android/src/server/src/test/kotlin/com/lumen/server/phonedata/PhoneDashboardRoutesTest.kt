package com.lumen.server.phonedata

import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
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
import kotlin.test.assertTrue

private const val TEST_TOKEN = "testtoken"

class PhoneDashboardRoutesTest {

	@Test
	fun `aggregate returns buckets in bearer-authed request`() = testApplication {
		val fakeRepo = AggregateFakeRepo().apply {
			bucketsOverride = listOf(
				PhoneDailyBucket("sms", 0L, 5L),
				PhoneDailyBucket("sms", 86_400_000L, 3L),
			)
		}
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { fakeRepo } }) }
			install(ContentNegotiation) { json(Json { encodeDefaults = true }) }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.get("/api/phone/aggregate?days=30") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
		}
		assertEquals(HttpStatusCode.OK, resp.status)
		val body = resp.body<PhoneAggregateResponse>()
		assertTrue(body.sinceEpochMs < body.untilEpochMs)
		assertEquals(2, body.buckets.size)
		assertEquals("sms", body.buckets.first().source)
	}

	@Test
	fun `aggregate rejects missing bearer`() = testApplication {
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { AggregateFakeRepo() } }) }
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }
		val resp = client.get("/api/phone/aggregate?days=30")
		assertEquals(HttpStatusCode.Unauthorized, resp.status)
	}

	@Test
	fun `aggregate clamps days to 1-365`() = testApplication {
		application {
			install(Koin) { modules(module { single<PhoneEventRepository> { AggregateFakeRepo() } }) }
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }
		val resp = client.get("/api/phone/aggregate?days=999") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
		}
		assertEquals(HttpStatusCode.OK, resp.status)
		val body = resp.body<PhoneAggregateResponse>()
		val spanMs = body.untilEpochMs - body.sinceEpochMs
		val maxMs = 365L * 24 * 60 * 60 * 1000
		assertTrue(spanMs <= maxMs + 1000)
	}
}

private class AggregateFakeRepo : PhoneEventRepository {
	var bucketsOverride: List<PhoneDailyBucket> = emptyList()
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck =
		PhoneEventBatchAck(accepted = 0, duplicates = 0)
	override fun status(): List<PhoneSourceStatus> = emptyList()
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> = emptyList()
	override fun markMemoryProcessed(ids: List<String>) {}
	override fun bumpMemoryAttempts(ids: List<String>) {}
	override fun listEvents(source: String?, beforeCapturedAtEpochMs: Long?, limit: Int): List<BrowsedPhoneEvent> = emptyList()
	override fun aggregateDaily(source: String?, sinceEpochMs: Long, untilEpochMs: Long): List<PhoneDailyBucket> = bucketsOverride
}
