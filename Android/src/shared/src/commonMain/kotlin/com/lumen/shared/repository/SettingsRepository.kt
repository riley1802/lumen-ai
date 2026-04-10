package com.lumen.shared.repository

import com.lumen.shared.data.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
	val settings: Flow<AppSettings>
	suspend fun updateSettings(settings: AppSettings)
	suspend fun getSettings(): AppSettings
}
