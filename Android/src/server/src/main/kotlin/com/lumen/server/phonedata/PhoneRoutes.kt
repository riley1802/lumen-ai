package com.lumen.server.phonedata

import com.lumen.server.service.EmbeddingService
import com.lumen.shared.repository.MemoryRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.response.respondTextWriter
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import org.koin.ktor.ext.inject
import org.slf4j.LoggerFactory

private val phoneRoutesLogger = LoggerFactory.getLogger("com.lumen.server.phonedata.PhoneRoutes")

fun Route.phoneRoutes(token: String) {
	val repo by inject<PhoneEventRepository>()
	val embeddingService by inject<EmbeddingService>()
	val memoryRepository by inject<MemoryRepository>()
	val phoneAskService by inject<PhoneAskService>()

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

		// Paged browse for the future quantified-self dashboard. Keyset pagination on
		// captured_at (descending) so clients can walk back in time without suffering
		// from offset drift as new rows arrive. Bounded `limit` to cap memory pressure.
		//
		// Example: GET /api/phone/events?source=sms&before=1712500000000&limit=100
		get("/events") {
			if (!call.authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@get
			}
			val source = call.request.queryParameters["source"]?.takeIf { it.isNotBlank() }
			val before = call.request.queryParameters["before"]?.toLongOrNull()
			val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 100
			val events = repo.listEvents(source, before, limit)
			val dtos = events.map { e ->
				BrowsedPhoneEventDto(
					id = e.id,
					source = e.source,
					eventHash = e.eventHash,
					capturedAtEpochMs = e.capturedAtEpochMs,
					ingestedAtEpochMs = e.ingestedAtEpochMs,
					memoryProcessed = e.memoryProcessed,
					payload = e.payload,
				)
			}
			val nextBefore = dtos.lastOrNull()?.capturedAtEpochMs
			call.respond(PhoneEventsPageResponse(events = dtos, nextBeforeCapturedAtEpochMs = nextBefore))
		}

		get("/aggregate") {
			if (!call.authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@get
			}
			val days = (call.request.queryParameters["days"]?.toIntOrNull() ?: 30).coerceIn(1, 365)
			val source = call.request.queryParameters["source"]?.takeIf { it.isNotBlank() }
			val now = System.currentTimeMillis()
			val since = now - days * 24L * 60 * 60 * 1000
			val buckets = repo.aggregateDaily(source, sinceEpochMs = since, untilEpochMs = now)
			call.respond(
				PhoneAggregateResponse(
					buckets = buckets.map { PhoneAggregateBucketDto(it.source, it.dayEpochMs, it.count) },
					sinceEpochMs = since,
					untilEpochMs = now,
				),
			)
		}

		// Phone-filtered RAG search. Embeds the query via the same Ollama pipeline
		// used by the enricher and runs a cosine-similarity lookup against the
		// phone-memory slice (sourceConversationId LIKE 'phone:%'). An optional
		// source filter narrows the search to a single capture surface.
		post("/search") {
			if (!call.authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@post
			}
			val req = try {
				call.receive<PhoneSearchRequest>()
			} catch (t: Throwable) {
				call.respondText("""{"error":"malformed request"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			if (req.query.isBlank()) {
				call.respondText("""{"error":"query required"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			if (req.source != null && req.source !in ALLOWED_PHONE_SOURCES) {
				call.respondText("""{"error":"unknown source"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			val embedding = embeddingService.embed(req.query)
			if (embedding == null) {
				call.respondText("""{"error":"embedding failed"}""", ContentType.Application.Json, HttpStatusCode.ServiceUnavailable)
				return@post
			}
			val hits = memoryRepository.getRelevantPhoneMemories(
				queryEmbedding = embedding,
				limit = req.limit.coerceIn(1, 100),
				sourceFilter = req.source,
			)
			val mappedHits = hits.mapNotNull { m ->
				val sourceConvoId = m.sourceConversationId
				if (sourceConvoId == null) {
					phoneRoutesLogger.warn(
						"phone search dropped hit with null sourceConversationId: memoryId={}",
						m.id,
					)
					null
				} else {
					PhoneSearchHitDto(
						memoryId = m.id,
						content = m.content,
						sourceConversationId = sourceConvoId,
						createdAtEpochMs = m.createdAt.toEpochMilliseconds(),
					)
				}
			}
			call.respond(PhoneSearchResponse(hits = mappedHits, query = req.query))
		}

		// Chat-with-your-phone-data. Stateless RAG over the phone-memory slice:
		// embed the question, pull top-K relevant phone memories, build a
		// system prompt from them, then stream raw Ollama JSON chunks back to
		// the caller as newline-delimited JSON. No conversation persistence.
		post("/ask") {
			if (!call.authorized(token)) {
				call.respondText("""{"error":"unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
				return@post
			}
			val req = try {
				call.receive<PhoneAskRequest>()
			} catch (t: Throwable) {
				call.respondText("""{"error":"malformed request"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			if (req.question.isBlank()) {
				call.respondText("""{"error":"question required"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			if (req.source != null && req.source !in ALLOWED_PHONE_SOURCES) {
				call.respondText("""{"error":"unknown source"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
				return@post
			}
			val embedding = embeddingService.embed(req.question)
			if (embedding == null) {
				call.respondText("""{"error":"embedding failed"}""", ContentType.Application.Json, HttpStatusCode.ServiceUnavailable)
				return@post
			}
			val memories = memoryRepository.getRelevantPhoneMemories(
				queryEmbedding = embedding,
				limit = req.memoryLimit.coerceIn(1, 30),
				sourceFilter = req.source,
			)
			val prompt = buildPhoneAskSystemPrompt(memories)
			call.respondTextWriter(contentType = ContentType.Application.Json, status = HttpStatusCode.OK) {
				phoneAskService.streamAnswer(
					model = req.model,
					systemPrompt = prompt,
					userQuestion = req.question,
				).collect { line ->
					write(line)
					write("\n")
					flush()
				}
			}
		}
	}
}

private fun buildPhoneAskSystemPrompt(memories: List<com.lumen.shared.data.MemoryEntry>): String {
	if (memories.isEmpty()) {
		return "You are Lumen's personal assistant answering questions about the user's phone data. " +
			"You have NO memories for this question — say so plainly if the question relies on remembered facts."
	}
	val section = memories.joinToString("\n") { m ->
		val convoId = m.sourceConversationId ?: "unknown"
		"- ${m.content}  (from $convoId)"
	}
	return """You are Lumen's personal assistant. The user is asking about their own phone data.
Answer from the memories below only. If the memories don't contain the answer, say so.

## Memories
$section"""
}

private fun io.ktor.server.application.ApplicationCall.authorized(expected: String): Boolean {
	val header = request.headers[HttpHeaders.Authorization] ?: return false
	val provided = header.removePrefix("Bearer ").trim()
	return provided == expected
}

// Keep this aligned with the collector sources the Android client ships. An
// allow-list (rather than free text) prevents accidental SQL-in-like exposure
// of new or deprecated source tags to unauthenticated search callers.
private val ALLOWED_PHONE_SOURCES = setOf(
	"sms", "calllog", "contacts", "calendar", "notification",
	"clipboard", "usagestats", "photos", "files", "location",
)
