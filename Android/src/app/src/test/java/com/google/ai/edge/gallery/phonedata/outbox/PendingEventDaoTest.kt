package com.google.ai.edge.gallery.phonedata.outbox

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Use bare Application to avoid GalleryApplication starting Koin on each test setUp.
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class PendingEventDaoTest {

	private lateinit var db: OutboxDatabase
	private lateinit var dao: PendingEventDao

	@Before
	fun setUp() {
		db = Room.inMemoryDatabaseBuilder(
			ApplicationProvider.getApplicationContext(),
			OutboxDatabase::class.java,
		).allowMainThreadQueries().build()
		dao = db.pendingEventDao()
	}

	@After
	fun tearDown() {
		db.close()
	}

	@Test
	fun `insertIgnore dedupes by event hash`() = runTest {
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))  // duplicate hash
		dao.insertIgnore(pending("h2", "sms", capturedAt = 2_000))

		val all = dao.peek(limit = 100)
		assertEquals(2, all.size)
	}

	@Test
	fun `peek returns events ordered by capturedAt ascending`() = runTest {
		dao.insertIgnore(pending("h2", "sms", capturedAt = 2_000))
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		dao.insertIgnore(pending("h3", "sms", capturedAt = 3_000))

		val all = dao.peek(limit = 100)
		assertEquals(listOf("h1", "h2", "h3"), all.map { it.eventHash })
	}

	@Test
	fun `deleteByIds removes only the specified rows`() = runTest {
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		dao.insertIgnore(pending("h2", "sms", capturedAt = 2_000))
		val rows = dao.peek(100)
		dao.deleteByIds(listOf(rows[0].id))
		val remaining = dao.peek(100)
		assertEquals(1, remaining.size)
		assertEquals("h2", remaining.first().eventHash)
	}

	@Test
	fun `pendingCount reflects current rows`() = runTest {
		assertEquals(0, dao.pendingCount())
		dao.insertIgnore(pending("h1", "sms", capturedAt = 1_000))
		assertEquals(1, dao.pendingCount())
	}

	private fun pending(hash: String, source: String, capturedAt: Long) = PendingEventEntity(
		id = java.util.UUID.randomUUID().toString(),
		source = source,
		eventHash = hash,
		capturedAtEpochMs = capturedAt,
		payloadJson = """{"body":"x"}""",
		attempts = 0,
		lastError = null,
	)
}
