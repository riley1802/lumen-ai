/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab.persistence

import com.google.ai.edge.gallery.customtasks.gardenlab.agent.AgentGenerationsStore
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.AgentHintStore
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.Generation

/**
 * Thin wrapper around [GardenLabDb] that adapts Room entities to the pure-Kotlin agent
 * interfaces. The agent loop never sees Room or Android types directly.
 */
class GardenLabRepository(private val db: GardenLabDb) :
  AgentGenerationsStore, AgentHintStore {

  // --- AgentGenerationsStore -------------------------------------------------

  override suspend fun latestGeneration(): Generation? =
    db.generationDao().latest()?.toDomain()

  override suspend fun recentGenerations(limit: Int): List<Generation> =
    db.generationDao().recent(limit).map { it.toDomain() }

  override suspend fun insert(row: Generation): Long =
    db.generationDao().insert(GenerationEntity.fromDomain(row))

  override suspend fun latestOkScript(): String? =
    db.generationDao().latestOk()?.script

  suspend fun allGenerations(): List<Generation> =
    db.generationDao().all().map { it.toDomain() }

  // --- AgentHintStore --------------------------------------------------------

  override suspend fun pendingHints(): List<String> {
    val row = ensureSettings()
    return decodeStringList(row.pendingUserHints)
  }

  override suspend fun clearHints() {
    db.settingsDao().setHints("[]")
  }

  suspend fun addHint(hint: String) {
    val row = ensureSettings()
    val list = decodeStringList(row.pendingUserHints).toMutableList()
    list += hint
    db.settingsDao().setHints(encodeStringList(list))
  }

  // --- settings --------------------------------------------------------------

  suspend fun settings(): SettingsEntity = ensureSettings()

  suspend fun setIntervalMinutes(minutes: Int) {
    ensureSettings()
    db.settingsDao().setInterval(minutes)
  }

  suspend fun setPaused(paused: Boolean) {
    ensureSettings()
    db.settingsDao().setPaused(paused)
  }

  private suspend fun ensureSettings(): SettingsEntity {
    val existing = db.settingsDao().get()
    if (existing != null) return existing
    val fresh = SettingsEntity()
    db.settingsDao().upsert(fresh)
    return fresh
  }

  // --- tiny JSON list codec (avoids adding kotlinx.serialization just for this) -----

  private fun encodeStringList(list: List<String>): String {
    val sb = StringBuilder("[")
    list.forEachIndexed { i, s ->
      if (i > 0) sb.append(',')
      sb.append('"').append(escapeJson(s)).append('"')
    }
    sb.append(']')
    return sb.toString()
  }

  private fun decodeStringList(json: String): List<String> {
    val trimmed = json.trim()
    if (trimmed.isEmpty() || trimmed == "[]") return emptyList()
    if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
    val out = mutableListOf<String>()
    var i = 1
    while (i < trimmed.length - 1) {
      while (i < trimmed.length - 1 && (trimmed[i] == ' ' || trimmed[i] == ',')) i++
      if (i >= trimmed.length - 1) break
      if (trimmed[i] != '"') { i++; continue }
      i++
      val sb = StringBuilder()
      while (i < trimmed.length - 1 && trimmed[i] != '"') {
        if (trimmed[i] == '\\' && i + 1 < trimmed.length - 1) {
          val e = trimmed[i + 1]
          sb.append(
            when (e) {
              'n' -> '\n'
              't' -> '\t'
              '"' -> '"'
              '\\' -> '\\'
              else -> e
            }
          )
          i += 2
        } else {
          sb.append(trimmed[i]); i++
        }
      }
      out += sb.toString()
      if (i < trimmed.length - 1) i++ // consume closing "
    }
    return out
  }

  private fun escapeJson(s: String): String {
    val sb = StringBuilder()
    for (c in s) when (c) {
      '\\' -> sb.append("\\\\")
      '"' -> sb.append("\\\"")
      '\n' -> sb.append("\\n")
      '\r' -> sb.append("\\r")
      '\t' -> sb.append("\\t")
      else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
    }
    return sb.toString()
  }
}
