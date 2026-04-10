package com.lumen.shared.repository

import kotlinx.coroutines.flow.Flow

data class ModelInfo(
	val name: String,
	val sizeBytes: Long,
	val isDownloaded: Boolean,
	val family: String = "",
)

sealed class PullProgress {
	data class Downloading(val completed: Long, val total: Long) : PullProgress()
	object Verifying : PullProgress()
	object Done : PullProgress()
	data class Error(val message: String) : PullProgress()
}

interface ModelRepository {
	suspend fun listModels(): List<ModelInfo>
	fun pullModel(name: String): Flow<PullProgress>
	suspend fun deleteModel(name: String)
	suspend fun isModelReady(name: String): Boolean
}
