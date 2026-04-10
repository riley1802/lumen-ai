package com.lumen.shared.repository

import com.lumen.shared.data.Conversation
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.ConversationSummary

interface ConversationRepository {
	suspend fun create(title: String? = null, deviceOrigin: String): Conversation
	suspend fun list(limit: Int = 50, offset: Int = 0): List<ConversationSummary>
	suspend fun get(conversationId: String): Conversation?
	suspend fun getMessages(conversationId: String): List<ConversationMessage>
	suspend fun appendMessage(conversationId: String, message: ConversationMessage)
	suspend fun updateTitle(conversationId: String, title: String)
	suspend fun delete(conversationId: String)
	suspend fun search(query: String, limit: Int = 20): List<ConversationSummary>
}
