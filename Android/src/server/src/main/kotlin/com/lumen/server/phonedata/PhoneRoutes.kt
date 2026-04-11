package com.lumen.server.phonedata

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.koin.ktor.ext.inject

fun Route.phoneRoutes(token: String) {
	val repo by inject<PhoneEventRepository>()

	route("/api/phone") {

		post("/events") {
			if (!call.authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@post
			}
			val deviceId = call.request.headers["X-Lumen-Device-Id"] ?: "unknown"
			val batch = try {
				call.receive<PhoneEventBatch>()
			} catch (t: Throwable) {
				call.respondText(
					"""{"error":"malformed batch: ${t.message}"}""",
					ContentType.Application.Json,
					HttpStatusCode.BadRequest,
				)
				return@post
			}
			val rejected = mutableListOf<PhoneEventRejection>()
			val valid = batch.events.filter { e ->
				val ok = e.id.isNotBlank() && e.source.isNotBlank() && e.eventHash.length in 1..64
				if (!ok) rejected += PhoneEventRejection(e.eventHash, "missing required fields")
				ok
			}
			val ack = repo.upsertBatch(deviceId, valid)
			call.respond(ack.copy(rejected = rejected))
		}

		get("/status") {
			if (!call.authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@get
			}
			call.respond(PhoneStatusResponse(sources = repo.status()))
		}
	}
}

private fun io.ktor.server.application.ApplicationCall.authorized(expected: String): Boolean {
	val header = request.headers[HttpHeaders.Authorization] ?: return false
	val provided = header.removePrefix("Bearer ").trim()
	return provided == expected
}
