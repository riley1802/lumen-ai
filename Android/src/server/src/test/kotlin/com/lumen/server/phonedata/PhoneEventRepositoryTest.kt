package com.lumen.server.phonedata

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
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PhoneEventRepositoryTest {

	private val pg = PostgreSQLContainer(
		DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres")
	).withDatabaseName("lumen_test").withUsername("lumen").withPassword("lumen")

	private lateinit var repo: PhoneEventRepository

	@BeforeAll
	fun setUp() {
		pg.start()
		Database.connect(pg.jdbcUrl, user = pg.username, password = pg.password)
		transaction {
			SchemaUtils.create(PhoneEvents)  // jsonb payload column is created by Exposed from the column type
		}
		repo = PostgresPhoneEventRepository()
	}

	@BeforeEach
	fun resetTable() {
		transaction { PhoneEvents.deleteAll() }
	}

	@AfterAll
	fun tearDown() {
		pg.stop()
	}

	@Test
	fun `upsertBatch inserts new events and reports duplicates`() {
		val events = listOf(
			phoneEvent(hash = "h1", source = "sms"),
			phoneEvent(hash = "h2", source = "sms"),
		)
		val first = repo.upsertBatch("dev1", events)
		assertEquals(2, first.accepted)
		assertEquals(0, first.duplicates)

		val second = repo.upsertBatch("dev1", events)
		assertEquals(0, second.accepted)
		assertEquals(2, second.duplicates)
	}

	@Test
	fun `status returns per-source counts and last captured`() {
		repo.upsertBatch("dev1", listOf(
			phoneEvent(hash = "s1", source = "sms", capturedAtEpochMs = 1_000),
			phoneEvent(hash = "s2", source = "sms", capturedAtEpochMs = 2_000),
			phoneEvent(hash = "c1", source = "calllog", capturedAtEpochMs = 1_500),
		))
		val status = repo.status()
		val sms = status.first { it.source == "sms" }
		val calls = status.first { it.source == "calllog" }
		assertEquals(2, sms.count)
		assertEquals(2_000, sms.lastCapturedAtEpochMs)
		assertEquals(1, calls.count)
	}

	@Test
	fun `claimUnprocessedMemoryWorthy returns rows then marks them processed`() {
		repo.upsertBatch("dev1", listOf(
			phoneEvent(hash = "m1", source = "sms"),
			phoneEvent(hash = "m2", source = "calllog"),  // not memory-worthy
			phoneEvent(hash = "m3", source = "notification"),
		))
		val claimed = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(2, claimed.size)
		assertTrue(claimed.all { it.source in setOf("sms", "notification") })
		assertEquals("hello", claimed.first().payload["body"])

		repo.markMemoryProcessed(claimed.map { it.id })

		val none = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(0, none.size)
	}

	@Test
	fun `bumpMemoryAttempts increments and stops claiming after 3`() {
		repo.upsertBatch("dev1", listOf(phoneEvent(hash = "b1", source = "sms")))
		val first = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(1, first.size)
		repo.bumpMemoryAttempts(first.map { it.id })
		repo.bumpMemoryAttempts(first.map { it.id })
		repo.bumpMemoryAttempts(first.map { it.id })
		val afterCap = repo.claimUnprocessedMemoryWorthy(limit = 10)
		assertEquals(0, afterCap.size)
	}

	private fun phoneEvent(
		hash: String,
		source: String,
		capturedAtEpochMs: Long = 1_000,
	) = PhoneEventDto(
		id = java.util.UUID.randomUUID().toString(),
		source = source,
		eventHash = hash,
		deviceId = "dev1",
		capturedAtEpochMs = capturedAtEpochMs,
		payload = mapOf("body" to "hello"),
	)
}
