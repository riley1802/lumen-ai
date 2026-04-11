package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

class PhoneDataPeriodicWorker(
	context: Context,
	params: WorkerParameters,
) : CoroutineWorker(context, params), KoinComponent {

	private val syncEngine: SyncEngine by inject()

	override suspend fun doWork(): Result {
		val result = syncEngine.flushOnce(batchSize = 500)
		return if (result.error == null) Result.success() else Result.retry()
	}

	companion object {
		const val UNIQUE_NAME = "phonedata-periodic-sync"

		fun schedule(context: Context) {
			val request = PeriodicWorkRequestBuilder<PhoneDataPeriodicWorker>(15, TimeUnit.MINUTES)
				.setConstraints(
					Constraints.Builder()
						.setRequiredNetworkType(NetworkType.CONNECTED)
						.build()
				)
				.build()
			WorkManager.getInstance(context)
				.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
		}

		fun cancel(context: Context) {
			WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
		}
	}
}
