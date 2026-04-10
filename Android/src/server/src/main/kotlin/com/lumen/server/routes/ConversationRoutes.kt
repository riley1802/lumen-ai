package com.lumen.server.routes

import com.lumen.shared.repository.ConversationRepository
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.koin.ktor.ext.inject

@Serializable
private data class UpdateTitleRequest(val title: String)

fun Route.conversationRoutes() {
	val conversationRepository by inject<ConversationRepository>()

	route("/api/conversations") {

		// GET /api/conversations — list conversations
		get {
			val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
			val offset = call.request.queryParameters["offset"]?.toIntOrNull() ?: 0
			val conversations = conversationRepository.list(limit, offset)
			call.respond(conversations)
		}

		// GET /api/conversations/search?q={query} — search across message content
		get("/search") {
			val query = call.request.queryParameters["q"]
				?: return@get call.respondText(
					"""{"error": "Query parameter 'q' is required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
			val results = conversationRepository.search(query, limit)
			call.respond(results)
		}

		// GET /api/conversations/{id} — get conversation detail
		get("/{id}") {
			val id = call.parameters["id"]
				?: return@get call.respondText(
					"""{"error": "Conversation ID required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			val conversation = conversationRepository.get(id)
				?: return@get call.respondText(
					"""{"error": "Conversation not found"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.NotFound,
				)
			call.respond(conversation)
		}

		// GET /api/conversations/{id}/messages — get all messages
		get("/{id}/messages") {
			val id = call.parameters["id"]
				?: return@get call.respondText(
					"""{"error": "Conversation ID required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			val messages = conversationRepository.getMessages(id)
			call.respond(messages)
		}

		// PUT /api/conversations/{id}/title — update conversation title
		put("/{id}/title") {
			val id = call.parameters["id"]
				?: return@put call.respondText(
					"""{"error": "Conversation ID required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			val request = call.receive<UpdateTitleRequest>()
			conversationRepository.updateTitle(id, request.title)
			call.respondText(
				"""{"status": "updated"}""",
				contentType = ContentType.Application.Json,
				status = HttpStatusCode.OK,
			)
		}

		// DELETE /api/conversations/{id} — delete conversation and its messages
		delete("/{id}") {
			val id = call.parameters["id"]
				?: return@delete call.respondText(
					"""{"error": "Conversation ID required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			conversationRepository.delete(id)
			call.respondText(
				"""{"status": "deleted"}""",
				contentType = ContentType.Application.Json,
				status = HttpStatusCode.OK,
			)
		}
	}
}
