package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeInferenceEngine(
	private val chatResponse: String = "fake response",
	private val ready: Boolean = true,
) : InferenceEngine {
	var lastMessages: List<ConversationMessage> = emptyList()
	var lastConfig: InferenceConfig? = null

	override suspend fun chat(
		messages: List<ConversationMessage>,
		config: InferenceConfig,
	): Flow<String> {
		lastMessages = messages
		lastConfig = config
		return flowOf(chatResponse)
	}

	override suspend fun generateWithImage(
		prompt: String,
		image: ByteArray,
		config: InferenceConfig,
	): Flow<String> = flowOf(chatResponse)

	override suspend fun transcribe(audio: ByteArray): String = "transcribed"

	override fun isReady(): Boolean = ready
}
