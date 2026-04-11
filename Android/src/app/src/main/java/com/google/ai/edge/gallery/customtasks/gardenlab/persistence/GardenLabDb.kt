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

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Room database that owns the Garden Lab tables. */
@Database(
  entities = [GenerationEntity::class, SettingsEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class GardenLabDb : RoomDatabase() {
  abstract fun generationDao(): GenerationDao
  abstract fun settingsDao(): SettingsDao

  companion object {
    @Volatile
    private var instance: GardenLabDb? = null

    fun get(context: Context): GardenLabDb {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          GardenLabDb::class.java,
          "gardenlab.db",
        )
          .fallbackToDestructiveMigration()
          .build()
          .also { instance = it }
      }
    }
  }
}
