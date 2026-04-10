package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InferenceEngineContractTest {
	private val engine = FakeInferenceEngine("hello world")

	@Test
	fun chat_returnsTokens() = runTest {
		val config = InferenceConfig(modelName = "test-model")
		val messages = listOf(ConversationMessage.user("hi"))
		val tokens = engine.chat(messages, config).toList()
		assertEquals(listOf("hello world"), tokens)
	}

	@Test
	fun chat_storesLastMessages() = runTest {
		val messages = listOf(ConversationMessage.user("ping"))
		engine.chat(messages, InferenceConfig("m"))
		assertEquals(messages, engine.lastMessages)
	}

	@Test
	fun isReady_reflectsConstructorArg() {
		assertTrue(FakeInferenceEngine(ready = true).isReady())
		assertTrue(!FakeInferenceEngine(ready = false).isReady())
	}
}
