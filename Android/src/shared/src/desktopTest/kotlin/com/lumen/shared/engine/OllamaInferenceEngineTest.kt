package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OllamaInferenceEngineTest {
	private fun mockEngine(responseLines: List<String>): MockEngine {
		return MockEngine { _ ->
			respond(
				content = ByteReadChannel(responseLines.joinToString("\n")),
				status = HttpStatusCode.OK,
				headers = headersOf(HttpHeaders.ContentType, "application/json"),
			)
		}
	}

	@Test
	fun chat_parsesStreamedTokens() = runTest {
		val engine = OllamaInferenceEngine(
			baseUrl = "http://localhost:11434",
			httpEngine = mockEngine(
				listOf(
					"""{"message":{"role":"assistant","content":"He"},"done":false}""",
					"""{"message":{"role":"assistant","content":"llo"},"done":false}""",
					"""{"message":{"role":"assistant","content":"!"},"done":true}""",
				)
			)
		)
		val tokens = engine.chat(
			listOf(ConversationMessage.user("hi")),
			InferenceConfig("gemma3:4b")
		).toList()
		assertEquals(listOf("He", "llo", "!"), tokens)
	}

	@Test
	fun isReady_returnsTrueWhenOllamaReachable() = runTest {
		val engine = OllamaInferenceEngine(
			baseUrl = "http://localhost:11434",
			httpEngine = MockEngine { respond("{}", HttpStatusCode.OK) },
		)
		assertTrue(engine.isReady())
	}
}
