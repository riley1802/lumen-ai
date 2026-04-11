package com.lumen.server.db

import com.lumen.shared.data.MemoryEntry
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Clock
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.deleteAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresMemoryRepositoryTest {

	private val pg = PostgreSQLContainer(
		DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres")
	).withDatabaseName("lumen_test").withUsername("lumen").withPassword("lumen")

	private lateinit var repo: PostgresMemoryRepository

	@BeforeAll
	fun setUp() {
		pg.start()
		Database.connect(pg.jdbcUrl, user = pg.username, password = pg.password)
		transaction {
			exec("CREATE EXTENSION IF NOT EXISTS vector")
			SchemaUtils.create(Memories)
			// Mirror DatabaseFactory: add embedding column and widen source_conversation_id.
			exec("ALTER TABLE memories ADD COLUMN IF NOT EXISTS embedding vector(768)")
			exec("ALTER TABLE memories ALTER COLUMN source_conversation_id TYPE TEXT")
		}
		repo = PostgresMemoryRepository()
	}

	@BeforeEach
	fun resetTable() {
		transaction { Memories.deleteAll() }
	}

	@AfterAll
	fun tearDown() {
		pg.stop()
	}

	@Test
	fun `getRelevantPhoneMemories returns only phone-sourced memories`() = runBlocking {
		repo.store(MemoryEntry("m1", "phone thing", "phone:sms:u1", Clock.System.now()), FloatArray(768) { 0.1f })
		repo.store(MemoryEntry("m2", "chat thing", "conv-42", Clock.System.now()), FloatArray(768) { 0.1f })
		val results = repo.getRelevantPhoneMemories(FloatArray(768) { 0.1f }, limit = 10)
		assertEquals(1, results.size)
		assertEquals("m1", results[0].id)
	}

	@Test
	fun `getRelevantPhoneMemories filters by source prefix`() = runBlocking {
		repo.store(MemoryEntry("m1", "sms thing", "phone:sms:u1", Clock.System.now()), FloatArray(768) { 0.1f })
		repo.store(MemoryEntry("m2", "cal thing", "phone:calendar:u2", Clock.System.now()), FloatArray(768) { 0.1f })
		val results = repo.getRelevantPhoneMemories(FloatArray(768) { 0.1f }, limit = 10, sourceFilter = "sms")
		assertEquals(1, results.size)
		assertEquals("m1", results[0].id)
	}

	@Test
	fun `getRelevantPhoneMemories escapes LIKE metacharacters in sourceFilter`() = runBlocking {
		repo.store(MemoryEntry("m1", "a", "phone:sms_test:u1", Clock.System.now()), FloatArray(768) { 0.1f })
		repo.store(MemoryEntry("m2", "b", "phone:smsXtest:u2", Clock.System.now()), FloatArray(768) { 0.1f })
		// Without escape, "sms_test" would match both (because _ = any char).
		// With escape, only m1 should match.
		val results = repo.getRelevantPhoneMemories(FloatArray(768) { 0.1f }, limit = 10, sourceFilter = "sms_test")
		assertEquals(1, results.size)
		assertEquals("m1", results[0].id)
	}
}
