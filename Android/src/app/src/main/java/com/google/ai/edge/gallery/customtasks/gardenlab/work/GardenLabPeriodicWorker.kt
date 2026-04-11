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
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.AgentLoop
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.LlmCaller
import com.google.ai.edge.gallery.customtasks.gardenlab.persistence.GardenLabDb
import com.google.ai.edge.gallery.customtasks.gardenlab.persistence.GardenLabRepository
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.ui.llmchat.LlmChatModelHelper
import com.google.ai.edge.gallery.ui.llmchat.LlmModelInstance
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "AGGardenLabWorker"

/**
 * Background worker that runs one Garden Lab iteration per wake-up.
 *
 * Mirrors PhoneDataPeriodicWorker in structure: a [CoroutineWorker] subclass, with a companion
 * helper for scheduling. The heavy lifting happens in [AgentLoop]; the worker just wires up the
 * on-device LLM call and the Room-backed repository.
 */
class GardenLabPeriodicWorker(
  context: Context,
  params: WorkerParameters,
) : CoroutineWorker(context, params) {

  override suspend fun doWork(): Result {
    return try {
      // Respect the pause flag.
      val repo = GardenLabRepository(GardenLabDb.get(applicationContext))
      val settings = repo.settings()
      if (settings.paused) {
        Log.d(TAG, "paused; skipping iteration")
        return Result.success()
      }

      // The chosen model is the single allowlisted one — see the spec's Open Questions block.
      // The worker is a no-op if the user hasn't downloaded it yet; we just return success so
      // WorkManager doesn't retry-storm us until the model actually exists.
      val model = GardenLabModelResolver.resolve(applicationContext)
      if (model == null) {
        Log.d(TAG, "model not available; skipping iteration")
        return Result.success()
      }

      val llm = LlmChatCaller(applicationContext, model)
      llm.ensureInitialized()
      val loop = AgentLoop(
        generations = repo,
        hints = repo,
        llm = llm,
      )
      val gen = loop.iterateOnce()
      Log.d(TAG, "Iteration complete: gen=${gen.genNumber} score=${gen.score} status=${gen.status}")
      llm.cleanUp()
      Result.success()
    } catch (e: Throwable) {
      Log.e(TAG, "iteration failed", e)
      Result.retry()
    }
  }
}

/**
 * Adapter that exposes [LlmChatModelHelper] through the plain [LlmCaller] interface.
 *
 * We initialize the engine at the start of the iteration, send a single message, and clean up.
 * This is intentionally heavyweight; running the agent every 30 minutes is cheap and sharing the
 * engine across UI + cron would introduce lifecycle edge cases we don't want.
 */
private class LlmChatCaller(
  private val context: Context,
  private val model: Model,
) : LlmCaller {
  private var initialized = false

  suspend fun ensureInitialized() {
    if (initialized) return
    suspendCancellableCoroutine<Unit> { cont ->
      LlmChatModelHelper.initialize(
        context = context,
        model = model,
        supportImage = false,
        supportAudio = false,
        systemInstruction = null,
        onDone = { error ->
          if (error.isNullOrEmpty()) cont.resume(Unit)
          else cont.resumeWithException(RuntimeException("init failed: $error"))
        },
      )
    }
    initialized = true
  }

  override suspend fun send(prompt: String): String {
    val instance = model.instance as? LlmModelInstance
      ?: throw RuntimeException("model not initialized")
    val response = instance.conversation.sendMessage(Contents.of(listOf(Content.Text(prompt))))
    return response.toString()
  }

  suspend fun cleanUp() {
    if (!initialized) return
    suspendCancellableCoroutine<Unit> { cont ->
      LlmChatModelHelper.cleanUp(model = model, onDone = { cont.resume(Unit) })
    }
    initialized = false
  }
}
