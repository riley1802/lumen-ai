package com.google.ai.edge.gallery.phonedata.collectors

import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Clipboard capture requires the app to be in the foreground (Android 10+).
 * Backfill is impossible — there is no clipboard history API. observe() hooks
 * the system clipboard and emits a RawEvent each time the primary clip changes.
 *
 * Android 12+ surfaces a system toast on every background clipboard read. That
 * is accepted as a feature, not hidden.
 */
class ClipboardCollector(private val context: Context) : Collector {

	override val source: String = "clipboard"

	@Volatile
	override var state: CollectorState = CollectorState.READY
		private set

	override suspend fun backfill(): Flow<RawEvent> = emptyFlow()

	override fun observe(): Flow<RawEvent> = callbackFlow {
		val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
		if (manager == null) {
			state = CollectorState.ERROR
			close()
			return@callbackFlow
		}
		val mainHandler = Handler(Looper.getMainLooper())
		val listener = ClipboardManager.OnPrimaryClipChangedListener {
			runCatching {
				val clip = manager.primaryClip ?: return@runCatching
				if (clip.itemCount == 0) return@runCatching
				val text = clip.getItemAt(0).coerceToText(context).toString()
				if (text.isBlank()) return@runCatching
				val now = System.currentTimeMillis()
				val label = clip.description?.label?.toString().orEmpty()
				trySend(
					RawEvent(
						source = source,
						naturalId = "$now:${text.hashCode()}",
						capturedAtEpochMs = now,
						payload = mapOf(
							"text" to text,
							"label" to label,
						),
					)
				)
			}
		}
		mainHandler.post { manager.addPrimaryClipChangedListener(listener) }
		awaitClose {
			mainHandler.post { manager.removePrimaryClipChangedListener(listener) }
		}
	}
}
