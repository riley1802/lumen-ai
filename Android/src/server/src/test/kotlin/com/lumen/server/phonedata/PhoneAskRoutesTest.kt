package com.lumen.server.phonedata

import com.lumen.server.service.EmbeddingService
import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TEST_TOKEN = "testtoken"

class PhoneAskRoutesTest {

	@Test
	fun `ask streams back fake ollama chunks`() = testApplication {
		val memoryRepo = FakeAskMemoryRepository().apply {
			relevantPhoneResults = listOf(
				MemoryEntry(
					id = "m1",
					content = "Alice texted: dinner Friday 7pm",
					sourceConversationId = "phone:sms:evt-1",
					createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
				),
			)
		}
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		val fakeAskService = FakeAskService(
			canned = listOf(
				"""{"message":{"role":"assistant","content":"Alice"}}""",
				"""{"message":{"role":"assistant","content":" said dinner Friday."},"done":true}""",
			),
		)

		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopAskPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
						single<PhoneAskService> { fakeAskService }
					},
				)
			}
			install(ContentNegotiation) { json(Json { encodeDefaults = true }) }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/ask") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneAskRequest(question = "what did alice text me"))
		}
		assertEquals(HttpStatusCode.OK, resp.status)
		val body = resp.bodyAsText()
		assertTrue(body.isNotEmpty(), "body should not be empty")
		assertTrue(body.contains("\"message\""), "body should contain first canned chunk: $body")
		assertTrue(body.contains("Alice"), "body should contain 'Alice': $body")
		assertTrue(body.contains("dinner Friday"), "body should contain 'dinner Friday': $body")
	}

	@Test
	fun `ask rejects blank question`() = testApplication {
		val memoryRepo = FakeAskMemoryRepository()
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		val fakeAskService = FakeAskService(canned = emptyList())
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopAskPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
						single<PhoneAskService> { fakeAskService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/ask") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneAskRequest(question = "  "))
		}
		assertEquals(HttpStatusCode.BadRequest, resp.status)
	}

	@Test
	fun `ask rejects missing bearer`() = testApplication {
		val memoryRepo = FakeAskMemoryRepository()
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		val fakeAskService = FakeAskService(canned = emptyList())
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopAskPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
						single<PhoneAskService> { fakeAskService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/ask") {
			contentType(ContentType.Application.Json)
			setBody(PhoneAskRequest(question = "x"))
		}
		assertEquals(HttpStatusCode.Unauthorized, resp.status)
	}

	@Test
	fun `ask rejects unknown source`() = testApplication {
		val memoryRepo = FakeAskMemoryRepository()
		val fakeEmbeddingService = fakeEmbeddingService(FloatArray(768) { 0.1f })
		val fakeAskService = FakeAskService(canned = emptyList())
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopAskPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
						single<PhoneAskService> { fakeAskService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/ask") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneAskRequest(question = "x", source = "invalid"))
		}
		assertEquals(HttpStatusCode.BadRequest, resp.status)
	}

	@Test
	fun `ask returns 503 when embedding fails`() = testApplication {
		val memoryRepo = ThrowingAskMemoryRepository()
		val fakeEmbeddingService = fakeFailingEmbeddingService()
		val fakeAskService = FakeAskService(canned = emptyList())
		application {
			install(Koin) {
				modules(
					module {
						single<PhoneEventRepository> { NoopAskPhoneEventRepository() }
						single<MemoryRepository> { memoryRepo }
						single { fakeEmbeddingService }
						single<PhoneAskService> { fakeAskService }
					},
				)
			}
			install(ContentNegotiation) { json() }
			routing { phoneRoutes(token = TEST_TOKEN) }
		}
		val client = createClient { install(ClientContentNegotiation) { json() } }

		val resp = client.post("/api/phone/ask") {
			headers { append(HttpHeaders.Authorization, "Bearer $TEST_TOKEN") }
			contentType(ContentType.Application.Json)
			setBody(PhoneAskRequest(question = "x"))
		}
		assertEquals(HttpStatusCode.ServiceUnavailable, resp.status)
	}
}

// Test fake — overrides streamAnswer to emit a fixed set of canned JSON lines
// without touching an HttpClient. This is why PhoneAskService is marked `open`.
private class FakeAskService(
	private val canned: List<String>,
) : PhoneAskService(
	client = HttpClient(MockEngine) { engine { addHandler { respond("") } } },
	ollamaUrl = "http://unused",
) {
	override fun streamAnswer(
		model: String,
		systemPrompt: String,
		userQuestion: String,
	): Flow<String> = flowOf(*canned.toTypedArray())
}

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

private class ThrowingAskMemoryRepository : MemoryRepository {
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

private class FakeAskMemoryRepository : MemoryRepository {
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

private class NoopAskPhoneEventRepository : PhoneEventRepository {
	override fun upsertBatch(deviceId: String, events: List<PhoneEventDto>): PhoneEventBatchAck =
		PhoneEventBatchAck(accepted = 0, duplicates = 0)
	override fun status(): List<PhoneSourceStatus> = emptyList()
	override fun claimUnprocessedMemoryWorthy(limit: Int): List<StoredPhoneEvent> = emptyList()
	override fun markMemoryProcessed(ids: List<String>) {}
	override fun bumpMemoryAttempts(ids: List<String>) {}
	override fun listEvents(source: String?, beforeCapturedAtEpochMs: Long?, limit: Int): List<BrowsedPhoneEvent> = emptyList()
	override fun aggregateDaily(source: String?, sinceEpochMs: Long, untilEpochMs: Long): List<PhoneDailyBucket> = emptyList()
}
