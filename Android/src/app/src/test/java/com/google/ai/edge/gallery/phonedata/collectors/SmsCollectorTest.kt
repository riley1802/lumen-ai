package com.google.ai.edge.gallery.phonedata.collectors

import android.content.ContentResolver
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.Telephony
import androidx.test.core.app.ApplicationProvider
import com.google.ai.edge.gallery.phonedata.CollectorState
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)  // bypass GalleryApplication.startKoin() in tests
class SmsCollectorTest {

	private lateinit var resolver: ContentResolver
	private lateinit var collector: SmsCollector

	@Before
	fun setUp() {
		val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
		resolver = ctx.contentResolver
		collector = SmsCollector(ctx)
	}

	@Test
	fun `backfill emits one event per SMS row`() = runTest {
		val cursor = MatrixCursor(arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE)).apply {
			addRow(arrayOf<Any>(1L, "+15551234", "hi", 1_000L, Telephony.Sms.MESSAGE_TYPE_INBOX))
			addRow(arrayOf<Any>(2L, "+15555678", "hello", 2_000L, Telephony.Sms.MESSAGE_TYPE_SENT))
		}
		ShadowContentResolver.registerProviderInternal(
			Telephony.Sms.CONTENT_URI.authority!!,
			TestSmsProvider(cursor),
		)

		val events = collector.backfill().toList()
		assertEquals(2, events.size)
		assertEquals("sms", events[0].source)
		assertEquals("hi", events[0].payload["body"])
		assertEquals("+15551234", events[0].payload["address"])
		assertEquals("inbox", events[0].payload["direction"])
		assertEquals("sent", events[1].payload["direction"])
		assertTrue(events.first().eventHash.length == 64)
	}

	@Test
	fun `backfill marks collector PAUSED_PERMISSION when SecurityException is thrown`() = runTest {
		ShadowContentResolver.registerProviderInternal(
			Telephony.Sms.CONTENT_URI.authority!!,
			ThrowingSmsProvider(),
		)

		val events = runCatching { collector.backfill().toList() }.getOrDefault(emptyList())
		assertEquals(emptyList(), events)
		assertEquals(CollectorState.PAUSED_PERMISSION, collector.state)
	}
}

private class TestSmsProvider(private val cursor: Cursor) : android.content.ContentProvider() {
	override fun onCreate() = true
	override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor = cursor
	override fun getType(uri: Uri): String? = null
	override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
	override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
	override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}

private class ThrowingSmsProvider : android.content.ContentProvider() {
	override fun onCreate() = true
	override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
		throw SecurityException("permission denied")
	override fun getType(uri: Uri): String? = null
	override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
	override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
	override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
