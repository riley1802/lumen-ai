package com.lumen.server.routes

import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import com.lumen.shared.repository.ConversationRepository
import com.lumen.server.service.ChatService
import com.lumen.server.service.MemoryExtractionService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.ktor.ext.inject
import org.slf4j.LoggerFactory

@Serializable
data class ChatRequest(
	val conversationId: String? = null,
	val model: String,
	val message: ChatMessagePayload,
	val config: ChatConfig = ChatConfig(),
	val deviceOrigin: String = "desktop",
)

@Serializable
data class ChatMessagePayload(
	val role: String = "user",
	val content: String,
)

@Serializable
data class ChatConfig(
	val temperature: Float = 0.7f,
	val topK: Int = 40,
	val topP: Float = 0.9f,
	val maxTokens: Int = 2048,
)

fun Route.chatRoutes() {
	val conversationRepository by inject<ConversationRepository>()
	val chatService by inject<ChatService>()
	val memoryExtractionService by inject<MemoryExtractionService>()
	val logger = LoggerFactory.getLogger("com.lumen.server.routes.ChatRoutes")
	val json = Json { ignoreUnknownKeys = true }

	route("/api") {

		// POST /api/chat — streaming chat endpoint
		post("/chat") {
			val request = call.receive<ChatRequest>()

			// Create conversation if needed
			val conversationId = request.conversationId
				?: conversationRepository.create(
					deviceOrigin = request.deviceOrigin,
				).id

			// Persist the user message
			val userMessage = ConversationMessage(
				role = MessageRole.USER,
				content = request.message.content,
			)
			conversationRepository.appendMessage(conversationId, userMessage)

			// Build inference config
			val config = InferenceConfig(
				modelName = request.model,
				temperature = request.config.temperature,
				topK = request.config.topK,
				topP = request.config.topP,
				maxTokens = request.config.maxTokens,
			)

			// Stream response from Ollama via ChatService
			val collectedLines = mutableListOf<String>()

			call.respondTextWriter(contentType = ContentType.Application.Json) {
				try {
					chatService.chat(conversationId, request.model, config).collect { line ->
						collectedLines.add(line)
						write(line)
						write("\n")
						flush()
					}
				} catch (e: Exception) {
					logger.error("Error during chat streaming", e)
					write("""{"error": "${e.message?.replace("\"", "\\\"")}"}""")
					write("\n")
					flush()
				}
			}

			// Persist the assistant message
			val fullResponse = chatService.extractResponseText(collectedLines)
			if (fullResponse.isNotEmpty()) {
				val assistantMessage = ConversationMessage(
					role = MessageRole.ASSISTANT,
					content = fullResponse,
				)
				conversationRepository.appendMessage(conversationId, assistantMessage)

				// Fire async memory extraction
				memoryExtractionService.extractAsync(
					conversationId = conversationId,
					userMessage = request.message.content,
					assistantMessage = fullResponse,
				)
			}
		}
	}
}
