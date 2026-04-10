package com.lumen.server.db

import com.lumen.shared.data.Conversation
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.ConversationSummary
import com.lumen.shared.data.MessageRole
import com.lumen.shared.repository.ConversationRepository
import kotlinx.datetime.Clock
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.statements.api.ExposedBlob
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import java.util.UUID

class PostgresConversationRepository : ConversationRepository {

	override suspend fun create(title: String?, deviceOrigin: String): Conversation =
		newSuspendedTransaction {
			val now = Clock.System.now()
			val id = UUID.randomUUID().toString()

			Conversations.insert {
				it[Conversations.id] = id
				it[Conversations.title] = title
				it[Conversations.createdAt] = now
				it[Conversations.updatedAt] = now
				it[Conversations.deviceOrigin] = deviceOrigin
			}

			Conversation(
				id = id,
				title = title,
				createdAt = now,
				updatedAt = now,
				deviceOrigin = deviceOrigin,
			)
		}

	override suspend fun list(limit: Int, offset: Int): List<ConversationSummary> =
		newSuspendedTransaction {
			Conversations
				.selectAll()
				.orderBy(Conversations.updatedAt, SortOrder.DESC)
				.limit(limit, offset.toLong())
				.map { row ->
					val convId = row[Conversations.id]
					val messageCount = Messages
						.select { Messages.conversationId eq convId }
						.count()
						.toInt()
					val lastMsg = Messages
						.select { Messages.conversationId eq convId }
						.orderBy(Messages.ordering, SortOrder.DESC)
						.limit(1)
						.firstOrNull()
						?.get(Messages.content)

					ConversationSummary(
						id = convId,
						title = row[Conversations.title],
						updatedAt = row[Conversations.updatedAt],
						messageCount = messageCount,
						lastMessage = lastMsg?.take(200),
					)
				}
		}

	override suspend fun get(conversationId: String): Conversation? =
		newSuspendedTransaction {
			Conversations
				.select { Conversations.id eq conversationId }
				.firstOrNull()
				?.let { row ->
					Conversation(
						id = row[Conversations.id],
						title = row[Conversations.title],
						createdAt = row[Conversations.createdAt],
						updatedAt = row[Conversations.updatedAt],
						deviceOrigin = row[Conversations.deviceOrigin],
					)
				}
		}

	override suspend fun getMessages(conversationId: String): List<ConversationMessage> =
		newSuspendedTransaction {
			Messages
				.select { Messages.conversationId eq conversationId }
				.orderBy(Messages.ordering, SortOrder.ASC)
				.map { row ->
					ConversationMessage(
						role = MessageRole.valueOf(row[Messages.role]),
						content = row[Messages.content],
						imageBytes = row[Messages.imageBytes]?.bytes,
						isThinking = row[Messages.isThinking],
					)
				}
		}

	override suspend fun appendMessage(conversationId: String, message: ConversationMessage) {
		newSuspendedTransaction {
			val nextOrder = Messages
				.select { Messages.conversationId eq conversationId }
				.count()
				.toInt()

			Messages.insert {
				it[Messages.id] = UUID.randomUUID().toString()
				it[Messages.conversationId] = conversationId
				it[Messages.role] = message.role.name
				it[Messages.content] = message.content
				it[Messages.imageBytes] = message.imageBytes?.let { bytes ->
					ExposedBlob(bytes)
				}
				it[Messages.isThinking] = message.isThinking
				it[Messages.createdAt] = Clock.System.now()
				it[Messages.ordering] = nextOrder
			}

			Conversations.update({ Conversations.id eq conversationId }) {
				it[Conversations.updatedAt] = Clock.System.now()
			}
		}
	}

	override suspend fun updateTitle(conversationId: String, title: String) {
		newSuspendedTransaction {
			Conversations.update({ Conversations.id eq conversationId }) {
				it[Conversations.title] = title
				it[Conversations.updatedAt] = Clock.System.now()
			}
		}
	}

	override suspend fun delete(conversationId: String) {
		newSuspendedTransaction {
			Messages.deleteWhere { Messages.conversationId eq conversationId }
			Conversations.deleteWhere { Conversations.id eq conversationId }
		}
	}

	override suspend fun search(query: String, limit: Int): List<ConversationSummary> =
		newSuspendedTransaction {
			val matchingConvIds = Messages
				.slice(Messages.conversationId)
				.select { Messages.content.lowerCase() like "%${query.lowercase()}%" }
				.withDistinct()
				.map { it[Messages.conversationId] }

			if (matchingConvIds.isEmpty()) return@newSuspendedTransaction emptyList()

			Conversations
				.select { Conversations.id inList matchingConvIds }
				.orderBy(Conversations.updatedAt, SortOrder.DESC)
				.limit(limit)
				.map { row ->
					val convId = row[Conversations.id]
					val messageCount = Messages
						.select { Messages.conversationId eq convId }
						.count()
						.toInt()
					val lastMsg = Messages
						.select { Messages.conversationId eq convId }
						.orderBy(Messages.ordering, SortOrder.DESC)
						.limit(1)
						.firstOrNull()
						?.get(Messages.content)

					ConversationSummary(
						id = convId,
						title = row[Conversations.title],
						updatedAt = row[Conversations.updatedAt],
						messageCount = messageCount,
						lastMessage = lastMsg?.take(200),
					)
				}
		}
}
