/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Owns the WorkManager unique work for the Garden Lab cron. */
object IterationScheduler {
  /** Unique periodic work name. */
  const val PERIODIC_NAME = "gardenlab_iterate"
  /** Unique one-shot work name for "Iterate Now". */
  const val ONE_SHOT_NAME = "gardenlab_iterate_once"

  /** Valid interval choices shown to the user, in minutes. */
  val INTERVAL_CHOICES = listOf(15, 30, 60, 180, 360, 720, 1440)

  /** Default interval = 30 minutes. */
  const val DEFAULT_INTERVAL_MIN = 30

  /** (Re)enqueue the periodic worker with [intervalMinutes]. */
  fun schedule(context: Context, intervalMinutes: Int) {
    val minutes = intervalMinutes.coerceAtLeast(15)
    val request = PeriodicWorkRequestBuilder<GardenLabPeriodicWorker>(
      minutes.toLong(), TimeUnit.MINUTES,
    )
      // No network constraint — the LLM is on-device. We also don't want battery-not-low because
      // the whole point is to run overnight while charging — that's the best case but we don't
      // require it.
      .setConstraints(Constraints.Builder().build())
      .build()
    WorkManager.getInstance(context)
      .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
  }

  /** Cancel the periodic worker (used by Pause). */
  fun cancel(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
  }

  /** Enqueue a one-shot run for "Iterate Now". */
  fun iterateNow(context: Context) {
    val request = OneTimeWorkRequestBuilder<GardenLabPeriodicWorker>().build()
    WorkManager.getInstance(context)
      .enqueueUniqueWork(
        ONE_SHOT_NAME,
        androidx.work.ExistingWorkPolicy.REPLACE,
        request,
      )
  }
}
