package com.lumen.shared.engine

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import kotlinx.coroutines.flow.Flow

interface InferenceEngine {
	suspend fun chat(
		messages: List<ConversationMessage>,
		config: InferenceConfig,
	): Flow<String>

	suspend fun generateWithImage(
		prompt: String,
		image: ByteArray,
		config: InferenceConfig,
	): Flow<String>

	suspend fun transcribe(audio: ByteArray): String

	fun isReady(): Boolean
}
