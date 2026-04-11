package com.lumen.server.phonedata

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Unit tests for [PhoneAskService] — isolates the service from the route layer so
 * we can exercise its real catch block (which the FakeAskService override in
 * PhoneAskRoutesTest deliberately bypasses).
 */
class PhoneAskServiceTest {

	@Test
	fun `streamAnswer error payload is valid single-line JSON when exception has newline`() {
		// MockEngine that throws an IOException with a multi-line message containing
		// embedded quotes — exactly the shape of real java.io exceptions that
		// previously produced invalid NDJSON from the old manual escaper.
		val failingClient = HttpClient(MockEngine) {
			engine {
				addHandler { throw java.io.IOException("line one\nline two with \"quotes\"") }
			}
		}
		val service = PhoneAskService(client = failingClient, ollamaUrl = "http://nowhere:1")

		val lines = runBlocking {
			service.streamAnswer(
				model = "m",
				systemPrompt = "s",
				userQuestion = "q",
			).toList()
		}

		assertEquals(1, lines.size, "should emit exactly one error line")
		val line = lines[0]
		assertTrue(!line.contains("\n"), "emitted line must not contain a literal newline: $line")
		// And it should be parseable as JSON:
		val parsed = Json.parseToJsonElement(line).jsonObject
		assertNotNull(parsed["error"], "payload must contain 'error' field")
	}
}
