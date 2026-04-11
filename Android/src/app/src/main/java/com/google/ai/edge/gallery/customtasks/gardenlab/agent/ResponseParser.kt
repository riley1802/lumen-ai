/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.agent

/** What [ResponseParser] pulled out of a model response. */
data class ParsedResponse(val critique: String, val script: String)

/**
 * Extracts the `<critique>...</critique>` and `<script>...</script>` blocks from a model
 * response.
 *
 * Tolerant of stray whitespace, text before/after the blocks, and (intentionally) Markdown fences
 * the model likes to add. Returns null if the `<script>` block is missing, which the agent loop
 * treats as a retry-once failure.
 */
object ResponseParser {
  private val CRITIQUE_RE =
    Regex("<critique>([\\s\\S]*?)</critique>", RegexOption.IGNORE_CASE)
  private val SCRIPT_RE =
    Regex("<script>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)

  fun parse(raw: String): ParsedResponse? {
    val script = SCRIPT_RE.find(raw)?.groupValues?.getOrNull(1) ?: return null
    val critique = CRITIQUE_RE.find(raw)?.groupValues?.getOrNull(1) ?: ""
    return ParsedResponse(
      critique = critique.trim(),
      script = stripFences(script.trim()),
    )
  }

  /** Models often wrap code in ``` fences even when asked not to — strip them. */
  private fun stripFences(s: String): String {
    var out = s
    val fence = Regex("^```[a-zA-Z]*\\s*\\n|\\n```\\s*$")
    out = fence.replace(out, "")
    if (out.startsWith("```")) out = out.removePrefix("```").trimStart()
    if (out.endsWith("```")) out = out.removeSuffix("```").trimEnd()
    return out.trim()
  }
}
