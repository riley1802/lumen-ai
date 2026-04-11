/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Science
import androidx.compose.runtime.Composable
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.customtasks.common.CustomTask
import com.google.ai.edge.gallery.customtasks.common.CustomTaskData
import com.google.ai.edge.gallery.data.BuiltInTaskId
import com.google.ai.edge.gallery.data.Category
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.Task
import com.google.ai.edge.gallery.ui.llmchat.LlmChatModelHelper
import kotlinx.coroutines.CoroutineScope

/**
 * The "Garden Lab" custom task — a sibling of Tiny Garden where the on-device LLM writes
 * scripts for a drone farming game and iterates on them on a cron.
 *
 * See `docs/superpowers/specs/2026-04-11-garden-lab-design.md` for the full design.
 */
class GardenLabTask : CustomTask {
  override val task = Task(
    id = BuiltInTaskId.LLM_GARDEN_LAB,
    label = "Garden Lab",
    category = Category.LLM,
    icon = Icons.Outlined.Science,
    description =
      "Watch your phone's local AI learn to farm. A Gemma model rewrites its own " +
        "GardenScript program on a schedule, scoring each attempt in a deterministic " +
        "8x8 drone sim. Drop hints into chat to steer the learning.",
    shortDescription = "Watch the on-device AI learn to farm",
    sourceCodeUrl =
      "https://github.com/google-ai-edge/gallery/blob/main/Android/src/app/src/main/java/com/google/ai/edge/gallery/customtasks/gardenlab",
    models = mutableListOf(),
    modelNames = listOf(GARDEN_LAB_MODEL_NAME),
    handleModelConfigChangesInTask = true,
    agentNameRes = R.string.chat_agent_agent_name,
    experimental = true,
    newFeature = true,
  )

  override fun initializeModelFn(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    onDone: (String) -> Unit,
  ) {
    // Reuse the standard LLM initializer. No tools / system prompt — the agent loop provides
    // its own prompt per iteration.
    LlmChatModelHelper.initialize(
      context = context,
      model = model,
      supportImage = false,
      supportAudio = false,
      onDone = onDone,
    )
  }

  override fun cleanUpModelFn(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    onDone: () -> Unit,
  ) {
    LlmChatModelHelper.cleanUp(model = model, onDone = onDone)
  }

  @Composable
  override fun MainScreen(data: Any) {
    val customTaskData = data as CustomTaskData
    GardenLabScreen(
      task = task,
      modelManagerViewModel = customTaskData.modelManagerViewModel,
      bottomPadding = customTaskData.bottomPadding,
    )
  }
}
