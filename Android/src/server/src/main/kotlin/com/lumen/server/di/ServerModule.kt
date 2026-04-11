package com.lumen.server.di

import com.lumen.server.db.DatabaseFactory
import com.lumen.server.db.PostgresConversationRepository
import com.lumen.server.db.PostgresMemoryRepository
import com.lumen.server.service.ChatService
import com.lumen.server.service.EmbeddingService
import com.lumen.server.service.MemoryExtractionService
import com.lumen.shared.repository.ConversationRepository
import com.lumen.shared.repository.MemoryRepository
import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import org.koin.dsl.module

val serverModule = module {
	val ollamaUrl = System.getenv("OLLAMA_URL") ?: "http://localhost:11434"
	val embeddingModel = System.getenv("EMBEDDING_MODEL") ?: "nomic-embed-text"
	val extractionModel = System.getenv("EXTRACTION_MODEL") ?: "gemma3:4b"

	single {
		HttpClient(CIO) {
			install(ContentNegotiation) {
				json(Json { ignoreUnknownKeys = true })
			}
			engine {
				requestTimeout = 120_000 // 2 minutes for long LLM responses
			}
		}
	}

	single { DatabaseFactory() }

	single<ConversationRepository> { PostgresConversationRepository() }

	single<MemoryRepository> { PostgresMemoryRepository() }

	single { EmbeddingService(get(), ollamaUrl, embeddingModel) }

	single { MemoryExtractionService(get(), ollamaUrl, extractionModel, get(), get()) }

	single { ChatService(get(), ollamaUrl, get(), get(), get()) }

	single { com.lumen.server.phonedata.PhoneAskService(get(), ollamaUrl) }

	single<com.lumen.server.phonedata.PhoneEventRepository> { com.lumen.server.phonedata.PostgresPhoneEventRepository() }
	single { com.lumen.server.phonedata.EmbeddingServiceAdapter(get()) }
	single { com.lumen.server.phonedata.PhoneMemoryEnricher(get(), get(), get<com.lumen.server.phonedata.EmbeddingServiceAdapter>()) }
}
