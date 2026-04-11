package com.lumen.server.phonedata

import kotlinx.serialization.Serializable

@Serializable
data class PhoneAskRequest(
	val question: String,
	val model: String = "gemma3:4b",
	val source: String? = null,
	val memoryLimit: Int = 10,
)
