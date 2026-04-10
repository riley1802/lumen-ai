package com.lumen.server.routes

import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import org.koin.ktor.ext.inject
import org.slf4j.LoggerFactory

fun Route.modelRoutes() {
	val client by inject<HttpClient>()
	val ollamaUrl = System.getenv("OLLAMA_URL") ?: "http://localhost:11434"
	val logger = LoggerFactory.getLogger("com.lumen.server.routes.ModelRoutes")

	route("/api/models") {

		// GET /api/models — proxy to Ollama GET /api/tags
		get {
			try {
				val response = client.get("$ollamaUrl/api/tags")
				call.respondText(
					text = response.bodyAsText(),
					contentType = ContentType.Application.Json,
					status = response.status,
				)
			} catch (e: Exception) {
				logger.error("Failed to list models from Ollama", e)
				call.respondText(
					text = """{"error": "Failed to connect to Ollama: ${e.message}"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.ServiceUnavailable,
				)
			}
		}

		// POST /api/models/pull — proxy to Ollama POST /api/pull (streaming)
		post("/pull") {
			try {
				val requestBody = call.receiveText()
				call.respondTextWriter(contentType = ContentType.Application.Json) {
					client.preparePost("$ollamaUrl/api/pull") {
						contentType(ContentType.Application.Json)
						setBody(requestBody)
					}.execute { response ->
						val channel = response.bodyAsChannel()
						while (!channel.isClosedForRead) {
							val line = channel.readUTF8Line() ?: break
							write(line)
							write("\n")
							flush()
						}
					}
				}
			} catch (e: Exception) {
				logger.error("Failed to pull model from Ollama", e)
				call.respondText(
					text = """{"error": "Failed to connect to Ollama: ${e.message}"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.ServiceUnavailable,
				)
			}
		}

		// DELETE /api/models/{name} — proxy to Ollama DELETE /api/delete
		delete("/{name}") {
			val modelName = call.parameters["name"]
				?: return@delete call.respondText(
					"""{"error": "Model name required"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.BadRequest,
				)

			try {
				val response = client.delete("$ollamaUrl/api/delete") {
					contentType(ContentType.Application.Json)
					setBody("""{"name":"$modelName"}""")
				}
				call.respondText(
					text = response.bodyAsText(),
					contentType = ContentType.Application.Json,
					status = response.status,
				)
			} catch (e: Exception) {
				logger.error("Failed to delete model from Ollama", e)
				call.respondText(
					text = """{"error": "Failed to connect to Ollama: ${e.message}"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.ServiceUnavailable,
				)
			}
		}

		// GET /api/models/status — health check (is Ollama reachable?)
		get("/status") {
			try {
				val response = client.get("$ollamaUrl/api/tags")
				if (response.status == HttpStatusCode.OK) {
					call.respondText(
						text = """{"status": "connected"}""",
						contentType = ContentType.Application.Json,
						status = HttpStatusCode.OK,
					)
				} else {
					call.respondText(
						text = """{"status": "error", "code": ${response.status.value}}""",
						contentType = ContentType.Application.Json,
						status = HttpStatusCode.ServiceUnavailable,
					)
				}
			} catch (e: Exception) {
				call.respondText(
					text = """{"status": "unreachable", "error": "${e.message}"}""",
					contentType = ContentType.Application.Json,
					status = HttpStatusCode.ServiceUnavailable,
				)
			}
		}
	}
}
