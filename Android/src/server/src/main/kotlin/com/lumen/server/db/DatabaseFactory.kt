package com.lumen.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction
import org.slf4j.LoggerFactory

class DatabaseFactory {

	private val logger = LoggerFactory.getLogger(DatabaseFactory::class.java)

	fun init() {
		val dbUrl = System.getenv("DB_URL") ?: "jdbc:postgresql://localhost:5432/lumen"
		val dbUser = System.getenv("DB_USER") ?: "lumen"
		val dbPassword = System.getenv("DB_PASSWORD") ?: "lumen"

		logger.info("Connecting to database at $dbUrl")

		val config = HikariConfig().apply {
			jdbcUrl = dbUrl
			username = dbUser
			password = dbPassword
			driverClassName = "org.postgresql.Driver"
			maximumPoolSize = 10
			isAutoCommit = false
			transactionIsolation = "TRANSACTION_REPEATABLE_READ"
			validate()
		}

		val dataSource = HikariDataSource(config)
		Database.connect(dataSource)

		transaction {
			exec("CREATE EXTENSION IF NOT EXISTS vector")

			SchemaUtils.create(Conversations, Messages, Memories)

			// Add the pgvector embedding column if it doesn't exist
			exec(
				"""
				DO ${'$'}${'$'}
				BEGIN
					IF NOT EXISTS (
						SELECT 1 FROM information_schema.columns
						WHERE table_name = 'memories' AND column_name = 'embedding'
					) THEN
						ALTER TABLE memories ADD COLUMN embedding vector(768);
					END IF;
				END
				${'$'}${'$'}
				""".trimIndent()
			)

			// Create an index on the embedding column for faster similarity search
			exec(
				"""
				CREATE INDEX IF NOT EXISTS memories_embedding_idx
				ON memories USING ivfflat (embedding vector_cosine_ops)
				WITH (lists = 100)
				""".trimIndent()
			)

			// Widen source_conversation_id so phone-derived memories (format
			// "phone:<source>:<uuid>" = ~46 chars) fit. Idempotent.
			exec("ALTER TABLE memories ALTER COLUMN source_conversation_id TYPE TEXT")

			SchemaUtils.create(com.lumen.server.phonedata.PhoneEvents)

			exec(
				"""
				CREATE INDEX IF NOT EXISTS phone_events_source_captured_idx
				ON phone_events (source, captured_at DESC)
				""".trimIndent()
			)

			exec(
				"""
				CREATE INDEX IF NOT EXISTS phone_events_memory_unprocessed_idx
				ON phone_events (memory_processed, source)
				WHERE memory_processed = false
				""".trimIndent()
			)
		}

		logger.info("Database initialized successfully")
	}
}
