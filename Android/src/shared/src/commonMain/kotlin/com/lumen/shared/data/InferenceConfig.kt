package com.lumen.shared.data

import kotlinx.serialization.Serializable

@Serializable
data class InferenceConfig(
	val modelName: String,
	val temperature: Float = 1.0f,
	val topK: Int = 40,
	val topP: Float = 0.95f,
	val maxTokens: Int = 2048,
	val thinkingEnabled: Boolean = false,
)
