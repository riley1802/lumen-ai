package com.google.ai.edge.gallery.phonedata.collectors

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.google.ai.edge.gallery.phonedata.Collector
import com.google.ai.edge.gallery.phonedata.CollectorState
import com.google.ai.edge.gallery.phonedata.RawEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class UsageStatsCollector(private val context: Context) : Collector {

	override val source: String = "usagestats"

	override val state: CollectorState
		get() = if (hasUsageAccess(context)) CollectorState.READY else CollectorState.PAUSED_PERMISSION

	override suspend fun backfill(): Flow<RawEvent> = flow {
		if (!hasUsageAccess(context)) return@flow
		val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
			?: return@flow
		val end = System.currentTimeMillis()
		val start = end - TimeUnit.DAYS.toMillis(30)
		val stats = runCatching {
			manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
		}.getOrNull().orEmpty()
		for (s in stats) {
			runCatching {
				val pkg = s.packageName ?: return@runCatching
				val totalMs = s.totalTimeInForeground
				if (totalMs <= 0) return@runCatching
				val captured = if (s.lastTimeUsed > 0) s.lastTimeUsed else s.lastTimeStamp
				emit(
					RawEvent(
						source = source,
						naturalId = "$pkg:${s.firstTimeStamp}",
						capturedAtEpochMs = captured,
						payload = mapOf(
							"package" to pkg,
							"totalTimeMs" to totalMs.toString(),
							"firstTimeStampMs" to s.firstTimeStamp.toString(),
							"lastTimeStampMs" to s.lastTimeStamp.toString(),
							"lastTimeUsedMs" to s.lastTimeUsed.toString(),
						),
					)
				)
			}
		}
	}

	// Poll every 15 min for new windows. UsageStats doesn't emit events; this is
	// a periodic sampler, which is fine given this collector captures interval data.
	override fun observe(): Flow<RawEvent> = callbackFlow {
		if (!hasUsageAccess(context)) {
			close()
			return@callbackFlow
		}
		val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
		if (manager == null) {
			close()
			return@callbackFlow
		}
		var lastPollEnd = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)
		val job = launch {
			while (true) {
				val now = System.currentTimeMillis()
				val stats = runCatching {
					manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, lastPollEnd, now)
				}.getOrNull().orEmpty()
				for (s in stats) {
					val pkg = s.packageName ?: continue
					val totalMs = s.totalTimeInForeground
					if (totalMs <= 0) continue
					trySend(
						RawEvent(
							source = source,
							naturalId = "$pkg:${s.firstTimeStamp}",
							capturedAtEpochMs = if (s.lastTimeUsed > 0) s.lastTimeUsed else s.lastTimeStamp,
							payload = mapOf(
								"package" to pkg,
								"totalTimeMs" to totalMs.toString(),
								"firstTimeStampMs" to s.firstTimeStamp.toString(),
								"lastTimeStampMs" to s.lastTimeStamp.toString(),
								"lastTimeUsedMs" to s.lastTimeUsed.toString(),
							),
						)
					)
				}
				lastPollEnd = now
				delay(TimeUnit.MINUTES.toMillis(15))
			}
		}
		awaitClose { job.cancel() }
	}

	companion object {
		fun hasUsageAccess(context: Context): Boolean {
			val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
				?: return false
			val mode = appOps.unsafeCheckOpNoThrow(
				AppOpsManager.OPSTR_GET_USAGE_STATS,
				Process.myUid(),
				context.packageName,
			)
			return mode == AppOpsManager.MODE_ALLOWED
		}
	}
}
