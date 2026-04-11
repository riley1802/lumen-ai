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

/**
 * The one-and-only model Garden Lab runs on. See the spec's Model lock section.
 * Reproducibility across generations depends on the model being fixed, so we don't expose a
 * picker.
 */
const val GARDEN_LAB_MODEL_NAME = "Gemma-4-E4B-it"

/** Live-mode wall-clock tick interval, in milliseconds. 500ms => ~8 min to run 1000 ticks. */
const val LIVE_TICK_INTERVAL_MS = 500L
