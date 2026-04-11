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

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.Generation

/** One row of the generation history. */
@Entity(tableName = "generations")
data class GenerationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "gen_number") val genNumber: Int,
  val ts: Long,
  val script: String,
  val score: Int,
  val critique: String,
  @ColumnInfo(name = "log_summary") val logSummary: String,
  /** One of `ok`, `compile_failed`, `runtime_error`. */
  val status: String,
) {
  fun toDomain(): Generation = Generation(
    id = id,
    genNumber = genNumber,
    ts = ts,
    script = script,
    score = score,
    critique = critique,
    logSummary = logSummary,
    status = when (status) {
      "ok" -> Generation.Status.OK
      "compile_failed" -> Generation.Status.COMPILE_FAILED
      else -> Generation.Status.RUNTIME_ERROR
    },
  )

  companion object {
    fun fromDomain(g: Generation): GenerationEntity = GenerationEntity(
      id = g.id,
      genNumber = g.genNumber,
      ts = g.ts,
      script = g.script,
      score = g.score,
      critique = g.critique,
      logSummary = g.logSummary,
      status = when (g.status) {
        Generation.Status.OK -> "ok"
        Generation.Status.COMPILE_FAILED -> "compile_failed"
        Generation.Status.RUNTIME_ERROR -> "runtime_error"
      },
    )
  }
}

@Dao
interface GenerationDao {
  @Insert
  suspend fun insert(row: GenerationEntity): Long

  @Query("SELECT * FROM generations ORDER BY gen_number DESC LIMIT 1")
  suspend fun latest(): GenerationEntity?

  @Query("SELECT * FROM generations ORDER BY gen_number DESC LIMIT :limit")
  suspend fun recent(limit: Int): List<GenerationEntity>

  @Query("SELECT * FROM generations WHERE status = 'ok' ORDER BY gen_number DESC LIMIT 1")
  suspend fun latestOk(): GenerationEntity?

  @Query("SELECT * FROM generations ORDER BY gen_number ASC")
  suspend fun all(): List<GenerationEntity>

  @Query("DELETE FROM generations")
  suspend fun clear()
}
