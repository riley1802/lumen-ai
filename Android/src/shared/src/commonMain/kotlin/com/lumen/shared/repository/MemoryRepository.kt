package com.lumen.shared.repository

import com.lumen.shared.data.MemoryEntry

interface MemoryRepository {
	suspend fun store(entry: MemoryEntry, embedding: FloatArray)
	suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int = 10): List<MemoryEntry>
	suspend fun getRelevantPhoneMemories(
		queryEmbedding: FloatArray,
		limit: Int,
		sourceFilter: String? = null,
	): List<MemoryEntry>
	suspend fun listAll(): List<MemoryEntry>
	suspend fun delete(id: String)
	suspend fun deleteByConversation(conversationId: String)
}
