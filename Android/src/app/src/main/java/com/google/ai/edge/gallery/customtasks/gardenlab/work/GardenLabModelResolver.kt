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
import com.google.ai.edge.gallery.customtasks.common.CustomTask
import com.google.ai.edge.gallery.customtasks.gardenlab.GARDEN_LAB_MODEL_NAME
import com.google.ai.edge.gallery.data.BuiltInTaskId
import com.google.ai.edge.gallery.data.Model
import org.koin.java.KoinJavaComponent

/**
 * Locates the single Garden-Lab-allowed [Model] for the background worker.
 *
 * Garden Lab is locked to `Gemma-4-E4B-it` — we don't show a picker. The worker pulls the task
 * instance via Koin, finds the first downloaded model, and hands it back. If nothing matches
 * (app never opened, model not downloaded, etc.) it returns null and the worker treats that as
 * "skip this iteration".
 */
object GardenLabModelResolver {
  fun resolve(context: Context): Model? {
    @Suppress("UNCHECKED_CAST")
    val customTasks = try {
      KoinJavaComponent.getKoin().get<Set<CustomTask>>()
    } catch (e: Throwable) {
      return null
    }
    val task = customTasks.firstOrNull { it.task.id == BuiltInTaskId.LLM_GARDEN_LAB } ?: return null
    // Prefer the allowed model name if it's in the task's materialized model list.
    val model = task.task.models.firstOrNull { it.name == GARDEN_LAB_MODEL_NAME }
      ?: task.task.models.firstOrNull()
      ?: return null
    // Check that the file is actually on-device before handing it back.
    val path = try {
      model.getPath(context)
    } catch (e: Throwable) {
      return null
    }
    val file = java.io.File(path)
    if (!file.exists() || file.length() == 0L) return null
    return model
  }
}
