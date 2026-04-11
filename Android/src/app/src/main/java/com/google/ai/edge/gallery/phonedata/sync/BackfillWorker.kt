package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventEntity
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.util.UUID

private const val KEY_SOURCE = "source"
const val BACKFILL_PROGRESS_ENQUEUED = "enqueued"
const val BACKFILL_PROGRESS_SOURCE = "source"

class BackfillWorker(
	context: Context,
	params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

	private val collectors: Set<Collector> by inject(named("phonedataCollectors"))
	private val dao: PendingEventDao by inject()
	private val json = Json { encodeDefaults = true }

	override suspend fun doWork(): Result {
		val source = inputData.getString(KEY_SOURCE) ?: return Result.failure()
		val collector = collectors.firstOrNull { it.source == source } ?: return Result.failure()

		var enqueued = 0
		try {
			collector.backfill().collect { raw ->
				dao.insertIgnore(
					PendingEventEntity(
						id = UUID.randomUUID().toString(),
						source = raw.source,
						eventHash = raw.eventHash,
						capturedAtEpochMs = raw.capturedAtEpochMs,
						payloadJson = json.encodeToString(raw.payload),
						attempts = 0,
						lastError = null,
					)
				)
				enqueued++
				// Publish progress every 50 rows so the UI can render Y / ? during backfill.
				// We don't know the total up front (ContentResolver cursors don't pre-count cheaply),
				// so the UI shows the running enqueued count rather than a percentage.
				if (enqueued % 50 == 0) {
					setProgress(workDataOf(
						BACKFILL_PROGRESS_SOURCE to source,
						BACKFILL_PROGRESS_ENQUEUED to enqueued,
					))
				}
			}
		} catch (t: Throwable) {
			return Result.failure(workDataOf("error" to t.message, BACKFILL_PROGRESS_ENQUEUED to enqueued))
		}
		return Result.success(workDataOf(BACKFILL_PROGRESS_ENQUEUED to enqueued))
	}

	companion object {
		fun uniqueName(source: String) = "phonedata-backfill-$source"

		fun enqueue(context: Context, source: String) {
			val request = OneTimeWorkRequestBuilder<BackfillWorker>()
				.setInputData(workDataOf(KEY_SOURCE to source))
				.build()
			WorkManager.getInstance(context)
				.enqueueUniqueWork(uniqueName(source), androidx.work.ExistingWorkPolicy.REPLACE, request)
		}
	}
}
