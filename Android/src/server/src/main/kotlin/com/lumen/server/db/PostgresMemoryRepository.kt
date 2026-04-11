package com.lumen.server.db

import com.lumen.shared.data.MemoryEntry
import com.lumen.shared.repository.MemoryRepository
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction

class PostgresMemoryRepository : MemoryRepository {

	override suspend fun store(entry: MemoryEntry, embedding: FloatArray) {
		newSuspendedTransaction {
			Memories.insert {
				it[Memories.id] = entry.id
				it[Memories.content] = entry.content
				it[Memories.sourceConversationId] = entry.sourceConversationId
				it[Memories.createdAt] = entry.createdAt
			}

			// Set the embedding via raw SQL since Exposed doesn't support pgvector natively
			val vectorString = embedding.joinToString(",", "[", "]")
			exec(
				"UPDATE memories SET embedding = '$vectorString'::vector WHERE id = '${entry.id}'"
			)
		}
	}

	override suspend fun getRelevant(queryEmbedding: FloatArray, limit: Int): List<MemoryEntry> =
		newSuspendedTransaction {
			val vectorString = queryEmbedding.joinToString(",", "[", "]")
			val results = mutableListOf<MemoryEntry>()

			exec(
				"""
				SELECT id, content, source_conversation_id, created_at
				FROM memories
				WHERE embedding IS NOT NULL
				ORDER BY embedding <=> '$vectorString'::vector
				LIMIT $limit
				""".trimIndent()
			) { rs ->
				while (rs.next()) {
					val timestamp = rs.getTimestamp("created_at")
					val instant = Instant.fromEpochMilliseconds(timestamp.time)
					results.add(
						MemoryEntry(
							id = rs.getString("id"),
							content = rs.getString("content"),
							sourceConversationId = rs.getString("source_conversation_id"),
							createdAt = instant,
						)
					)
				}
			}

			results
		}

	override suspend fun getRelevantPhoneMemories(
		queryEmbedding: FloatArray,
		limit: Int,
		sourceFilter: String?,
	): List<MemoryEntry> = newSuspendedTransaction {
		val vectorString = queryEmbedding.joinToString(",", "[", "]")
		val results = mutableListOf<MemoryEntry>()
		val safeFilter = sourceFilter
			?.replace("\\", "\\\\")
			?.replace("'", "")
			?.replace("%", "\\%")
			?.replace("_", "\\_")
		val prefix = if (safeFilter != null) "phone:$safeFilter:" else "phone:"
		exec(
			"""
			SELECT id, content, source_conversation_id, created_at
			FROM memories
			WHERE embedding IS NOT NULL
			  AND source_conversation_id LIKE '$prefix%' ESCAPE '\'
			ORDER BY embedding <=> '$vectorString'::vector
			LIMIT ${limit.coerceIn(1, 100)}
			""".trimIndent()
		) { rs ->
			while (rs.next()) {
				val timestamp = rs.getTimestamp("created_at")
				results.add(
					MemoryEntry(
						id = rs.getString("id"),
						content = rs.getString("content"),
						sourceConversationId = rs.getString("source_conversation_id"),
						createdAt = Instant.fromEpochMilliseconds(timestamp.time),
					)
				)
			}
		}
		results
	}

	override suspend fun listAll(): List<MemoryEntry> =
		newSuspendedTransaction {
			Memories
				.selectAll()
				.orderBy(Memories.createdAt, SortOrder.DESC)
				.map { row ->
					MemoryEntry(
						id = row[Memories.id],
						content = row[Memories.content],
						sourceConversationId = row[Memories.sourceConversationId],
						createdAt = row[Memories.createdAt],
					)
				}
		}

	override suspend fun delete(id: String) {
		newSuspendedTransaction {
			Memories.deleteWhere { Memories.id eq id }
		}
	}

	override suspend fun deleteByConversation(conversationId: String) {
		newSuspendedTransaction {
			Memories.deleteWhere { Memories.sourceConversationId eq conversationId }
		}
	}

	/**
	 * Check cosine similarity between a query embedding and an existing memory.
	 * Returns the cosine distance (lower = more similar).
	 */
	suspend fun cosineSimilarity(queryEmbedding: FloatArray, memoryId: String): Float? =
		newSuspendedTransaction {
			val vectorString = queryEmbedding.joinToString(",", "[", "]")
			var result: Float? = null

			exec(
				"""
				SELECT embedding <=> '$vectorString'::vector AS distance
				FROM memories
				WHERE id = '$memoryId' AND embedding IS NOT NULL
				""".trimIndent()
			) { rs ->
				if (rs.next()) {
					result = rs.getFloat("distance")
				}
			}

			result
		}
}
