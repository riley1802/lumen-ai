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
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/** Single-row config table for Garden Lab. */
@Entity(tableName = "settings")
data class SettingsEntity(
  /** Always 1 — we keep one row. */
  @PrimaryKey val id: Int = 1,
  @ColumnInfo(name = "cron_interval_min") val cronIntervalMin: Int = 30,
  val paused: Boolean = false,
  /** JSON array of strings. */
  @ColumnInfo(name = "pending_user_hints") val pendingUserHints: String = "[]",
)

@Dao
interface SettingsDao {
  @Query("SELECT * FROM settings WHERE id = 1")
  suspend fun get(): SettingsEntity?

  @Upsert
  suspend fun upsert(row: SettingsEntity)

  @Query("UPDATE settings SET cron_interval_min = :minutes WHERE id = 1")
  suspend fun setInterval(minutes: Int)

  @Query("UPDATE settings SET paused = :paused WHERE id = 1")
  suspend fun setPaused(paused: Boolean)

  @Query("UPDATE settings SET pending_user_hints = :json WHERE id = 1")
  suspend fun setHints(json: String)
}
