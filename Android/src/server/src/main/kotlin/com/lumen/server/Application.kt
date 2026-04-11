package com.lumen.server

import com.lumen.server.db.DatabaseFactory
import com.lumen.server.di.serverModule
import com.lumen.server.phonedata.PhoneMemoryEnricher
import com.lumen.server.phonedata.phoneDataPairRoutes
import com.lumen.server.phonedata.phoneRoutes
import com.lumen.server.routes.chatRoutes
import com.lumen.server.routes.conversationRoutes
import com.lumen.server.routes.memoryRoutes
import com.lumen.server.routes.modelRoutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.ktor.ext.get as koinGet
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import kotlinx.serialization.json.Json
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger
import org.slf4j.LoggerFactory

fun main() {
    val port = System.getenv("SERVER_PORT")?.toIntOrNull() ?: 8080
    val logger = LoggerFactory.getLogger("com.lumen.server.Application")

    logger.info("Starting Lumen server on port $port")

    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        configureServer()
    }.start(wait = true)
}

fun Application.configureServer() {
    val logger = LoggerFactory.getLogger("com.lumen.server.Application")

    install(Koin) {
        slf4jLogger()
        modules(serverModule)
    }

    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        })
    }

    install(CORS) {
        anyHost()
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Options)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
    }

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            logger.error("Unhandled exception", cause)
            call.respondText(
                text = """{"error": "${cause.message?.replace("\"", "\\\"")}"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.InternalServerError,
            )
        }
    }

    install(CallLogging)

    install(WebSockets)

    val dbFactory = DatabaseFactory()
    dbFactory.init()
    logger.info("Database initialized")

    val phoneToken = System.getenv("PHONE_DATA_TOKEN") ?: error("PHONE_DATA_TOKEN env var required")
    val phoneHost = System.getenv("PHONE_DATA_HOST")
        ?: error("PHONE_DATA_HOST env var required (set to the Tailscale MagicDNS hostname the phone should use, e.g. desktop.tailnet.ts.net)")
    val phonePort = System.getenv("SERVER_PORT")?.toIntOrNull() ?: 8080
    logger.warn("Pairing QR endpoint /api/pair/qr is exposed without auth on this server — do NOT bind to a public network")
    val enricher = koinGet<PhoneMemoryEnricher>()
    enricher.start(CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.IO))
    logger.info("Phone memory enricher started")

    routing {
        get("/health") {
            call.respondText("OK", status = HttpStatusCode.OK)
        }
        chatRoutes()
        conversationRoutes()
        memoryRoutes()
        modelRoutes()
        phoneRoutes(token = phoneToken)
        phoneDataPairRoutes(host = phoneHost, port = phonePort, token = phoneToken)
    }
}
