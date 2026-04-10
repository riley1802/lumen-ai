package com.lumen.server.routes

import com.lumen.shared.repository.MemoryRepository
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject

fun Route.memoryRoutes() {
	val memoryRepository by inject<MemoryRepository>()

	route("/api/memories") {

		// GET /api/memories — list all stored memories
		get {
			val memories = memoryRepository.listAll()
			call.respond(memories)
		}

		// DELETE /api/memories/{id} — delete a specific memory
		delete("/{id}") {
			val id = call.parameters["id"]
				?: return@delete call.respondText(
					"""{"error": "Memory ID required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			memoryRepository.delete(id)
			call.respondText(
				"""{"status": "deleted"}""",
				contentType = ContentType.Application.Json,
				status = HttpStatusCode.OK,
			)
		}

		// DELETE /api/memories?conversationId={id} — delete all memories from a conversation
		delete {
			val conversationId = call.request.queryParameters["conversationId"]
				?: return@delete call.respondText(
					"""{"error": "Query parameter 'conversationId' is required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)
			memoryRepository.deleteByConversation(conversationId)
			call.respondText(
				"""{"status": "deleted"}""",
				contentType = ContentType.Application.Json,
				status = HttpStatusCode.OK,
			)
		}
	}
}
