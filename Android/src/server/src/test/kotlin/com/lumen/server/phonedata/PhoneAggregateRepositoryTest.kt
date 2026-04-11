package com.lumen.server.phonedata

import kotlinx.datetime.Instant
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
class PhoneAggregateRepositoryTest {

	private val pg = PostgreSQLContainer(
		DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres")
	).withDatabaseName("lumen_test").withUsername("lumen").withPassword("lumen")

	private lateinit var repo: PhoneEventRepository

	@BeforeAll
	fun setUp() {
		pg.start()
		Database.connect(pg.jdbcUrl, user = pg.username, password = pg.password)
		transaction {
			SchemaUtils.create(PhoneEvents)
		}
		repo = PostgresPhoneEventRepository()
	}

	@BeforeEach
	fun seed() {
		transaction { PhoneEvents.deleteAll() }
		val day1 = Instant.parse("2026-04-01T12:00:00Z").toEpochMilliseconds()
		val day2 = Instant.parse("2026-04-02T12:00:00Z").toEpochMilliseconds()
		repo.upsertBatch("dev1", listOf(
			evt("sms", "s1", day1),
			evt("sms", "s2", day1),
			evt("sms", "s3", day2),
			evt("calllog", "c1", day1),
		))
	}

	@AfterAll
	fun tearDown() {
		pg.stop()
	}

	@Test
	fun `aggregateDaily returns per-day counts for all sources`() {
		val since = Instant.parse("2026-04-01T00:00:00Z").toEpochMilliseconds()
		val until = Instant.parse("2026-04-03T00:00:00Z").toEpochMilliseconds()
		val buckets = repo.aggregateDaily(source = null, sinceEpochMs = since, untilEpochMs = until)
		assertEquals(3, buckets.size)
		val sms = buckets.filter { it.source == "sms" }.sortedBy { it.dayEpochMs }
		assertEquals(2L, sms[0].count)
		assertEquals(1L, sms[1].count)
		assertTrue(buckets.any { it.source == "calllog" && it.count == 1L })
	}

	@Test
	fun `aggregateDaily filters by source`() {
		val since = Instant.parse("2026-04-01T00:00:00Z").toEpochMilliseconds()
		val until = Instant.parse("2026-04-03T00:00:00Z").toEpochMilliseconds()
		val buckets = repo.aggregateDaily(source = "sms", sinceEpochMs = since, untilEpochMs = until)
		assertEquals(2, buckets.size)
		assertTrue(buckets.all { it.source == "sms" })
	}

	private fun evt(source: String, id: String, atMs: Long) = PhoneEventDto(
		id = id,
		source = source,
		eventHash = "h-$id",
		capturedAtEpochMs = atMs,
		payload = mapOf("body" to id),
	)
}
