package com.lumen.shared.repository

import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OllamaModelRepositoryTest {
	@Test
	fun listModels_parsesTagsResponse() = runTest {
		val mockEngine = MockEngine { request ->
			when (request.url.encodedPath) {
				"/api/tags" -> respond(
					content = """{"models":[{"name":"gemma3:4b","size":2500000000},{"name":"llama3.2:3b","size":2000000000}]}""",
					status = HttpStatusCode.OK,
					headers = headersOf(HttpHeaders.ContentType, "application/json"),
				)
				else -> respond("", HttpStatusCode.NotFound)
			}
		}
		val repo = OllamaModelRepository(baseUrl = "http://localhost:11434", httpEngine = mockEngine)
		val models = repo.listModels()
		assertEquals(2, models.size)
		assertEquals("gemma3:4b", models[0].name)
		assertTrue(models[0].isDownloaded)
		assertEquals(2_500_000_000L, models[0].sizeBytes)
	}

	@Test
	fun isModelReady_trueWhenInList() = runTest {
		val mockEngine = MockEngine { _ ->
			respond(
				"""{"models":[{"name":"gemma3:4b","size":1000}]}""",
				HttpStatusCode.OK,
				headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
		val repo = OllamaModelRepository(baseUrl = "http://localhost:11434", httpEngine = mockEngine)
		assertTrue(repo.isModelReady("gemma3:4b"))
		assertTrue(!repo.isModelReady("missing:model"))
	}
}
