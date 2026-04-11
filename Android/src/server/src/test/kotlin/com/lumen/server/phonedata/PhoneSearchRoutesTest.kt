package com.lumen.server.phonedata

import com.lumen.server.service.EmbeddingService
import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.utils.io.ByteReadChannel
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TEST_TOKEN = "testtoken"

class PhoneSearchRoutesTest {

	@Test
	fun `search returns hits for bearer-authed request`() = testApplication {
		val memoryRepo = FakeSearchMemoryRepository().apply {
			relevantPhoneResults = listOf(
				MemoryEntry(
					id = "m1",
					content = "Dinner with Mom on Friday at 7",
					sourceConversationId = "phone:sms:evt-1",
					createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
				),
			)
		}
		val embedding = FloatArray(768) { 0.1f }
		val fakeEmbeddingService = fakeEmbeddingService(embedding)

		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
					},
				)
			}
			install(ContentNegotiation) { json(Json { encodeDefaults = true }) }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/search") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneSearchRequest(query = "dinner plans", limit = 5))
		}
		assertEquals(HttpStatusCode.OK, resp.status)
		val body = resp.body<PhoneSearchResponse>()
		assertEquals("dinner plans", body.query)
		assertTrue(body.hits.size <= 5)
		assertTrue(body.hits.isNotEmpty())
		assertEquals("m1", body.hits.first().memoryId)
		assertEquals("phone:sms:evt-1", body.hits.first().sourceConversationId)
	}

	@Test
	fun `search rejects blank query`() = testApplication {
		val memoryRepo = FakeSearchMemoryRepository()
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/search") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneSearchRequest(query = "  ", limit = 5))
		}
		assertEquals(HttpStatusCode.BadRequest, resp.status)
	}

	@Test
	fun `search rejects unknown source`() = testApplication {
		val memoryRepo = FakeSearchMemoryRepository()
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/search") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneSearchRequest(query = "x", source = "invalid", limit = 5))
		}
		assertEquals(HttpStatusCode.BadRequest, resp.status)
	}

	@Test
	fun `search returns 503 when embedding fails`() = testApplication {
		val memoryRepo = ThrowingSearchMemoryRepository()
		val fakeEmbeddingService = fakeFailingEmbeddingService()
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/search") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneSearchRequest(query = "dinner", limit = 5))
		}
		assertEquals(HttpStatusCode.ServiceUnavailable, resp.status)
	}

	@Test
	fun `search rejects missing bearer`() = testApplication {
		val memoryRepo = FakeSearchMemoryRepository()
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/search") {
			contentType(ContentType.Application.Json)
			setBody(PhoneSearchRequest(query = "x"))
		}
		assertEquals(HttpStatusCode.Unauthorized, resp.status)
	}
}

// Build a real EmbeddingService wired to a MockEngine-backed HttpClient that
// always responds to /api/embed with a single canned embedding vector. This
// lets us satisfy Koin's single<EmbeddingService> binding without making the
// production class open or introducing an interface.
private fun fakeEmbeddingService(vector: FloatArray): EmbeddingService {
	val floats = vector.joinToString(prefix = "[", postfix = "]") { it.toString() }
	val responseJson = """{"embeddings":[$floats]}"""
	val mockClient = HttpClient(MockEngine) {
		engine {
			addHandler { _ ->
				respond(
					content = ByteReadChannel(responseJson),
					status = HttpStatusCode.OK,
					headers = headersOf(HttpHeaders.ContentType, "application/json"),
				)
			}
		}
	}
	return EmbeddingService(mockClient, "http://mock", "nomic-embed-text")
}

// Build an EmbeddingService whose backing HttpClient always returns 503. The
// production EmbeddingService.embed() treats any non-OK status as failure and
// returns null, which is exactly the path we want to exercise here.
private fun fakeFailingEmbeddingService(): EmbeddingService {
	val mockClient = HttpClient(MockEngine) {
		engine {
			addHandler { _ ->
				respond(
					content = ByteReadChannel("""{"error":"model unavailable"}"""),
					status = HttpStatusCode.ServiceUnavailable,
					headers = headersOf(HttpHeaders.ContentType, "application/json"),
				)
			}
		}
	}
	return EmbeddingService(mockClient, "http://mock", "nomic-embed-text")
}

// Memory repo variant whose getRelevantPhoneMemories throws if called — used
// to prove the 503 embedding-failure path short-circuits before touching the
// memory layer.
private class ThrowingSearchMemoryRepository : MemoryRepository {
	override suspend fun store(entry: MemoryEntry, embedding: FloatArray) {}
	override suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int): List<MemoryEntry> = emptyList()
	override suspend fun getRelevantPhoneMemories(
		queryEmbedding: FloatArray,
		limit: Int,
		sourceFilter: String?,
	): List<MemoryEntry> = throw AssertionError("getRelevantPhoneMemories must not be called when embedding fails")
	override suspend fun listAll(): List<MemoryEntry> = emptyList()
	override suspend fun delete(id: String) {}
	override suspend fun deleteByConversation(conversationId: String) {}
}

private class FakeSearchMemoryRepository : MemoryRepository {
	var relevantPhoneResults: List<MemoryEntry> = emptyList()
	override suspend fun store(entry: MemoryEntry, embedding: FloatArray) {}
	override suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int): List<MemoryEntry> = emptyList()
	override suspend fun getRelevantPhoneMemories(
		queryEmbedding: FloatArray,
		limit: Int,
		sourceFilter: String?,
	): List<MemoryEntry> = relevantPhoneResults.take(limit)
	override suspend fun listAll(): List<MemoryEntry> = emptyList()
	override suspend fun delete(id: String) {}
	override suspend fun deleteByConversation(conversationId: String) {}
}

private class NoopPhoneEventRepository : PhoneEventRepository {
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck =
		PhoneEventBatchAck(accepted = 0, duplicates = 0)
	override fun status(): List<PhoneSourceStatus> = emptyList()
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> = emptyList()
	override fun markMemoryProcessed(ids: List<String>) {}
	override fun bumpMemoryAttempts(ids: List<String>) {}
	override fun listEvents(source: String?, beforeCapturedAtEpochMs: Long?, limit: Int): List<BrowsedPhoneEvent> = emptyList()
	override fun aggregateDaily(source: String?, sinceEpochMs: Long, untilEpochMs: Long): List<PhoneDailyBucket> = emptyList()
}
