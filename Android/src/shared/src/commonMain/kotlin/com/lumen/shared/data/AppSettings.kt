package com.lumen.shared.data

import kotlinx.serialization.Serializable

enum class AppTheme { SYSTEM, LIGHT, DARK }

@Serializable
data class AppSettings(
	val theme: AppTheme = AppTheme.SYSTEM,
	val ollamaBaseUrl: String = "http://localhost:11434",
	val defaultModelName: String = "",
)
