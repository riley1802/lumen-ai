package com.lumen.shared.settings

import com.lumen.shared.data.AppSettings
import com.lumen.shared.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File

class JvmSettingsRepository(
	private val configDir: File = defaultConfigDir(),
) : SettingsRepository {
	private val settingsFile = File(configDir, "settings.json")
	private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
	private val _settings = MutableStateFlow(loadFromDisk())

	override val settings: Flow<AppSettings> = _settings.asStateFlow()

	override suspend fun getSettings(): AppSettings = _settings.value

	override suspend fun updateSettings(settings: AppSettings) {
		saveToDisk(settings)
		_settings.value = settings
	}

	private fun loadFromDisk(): AppSettings {
		return try {
			if (settingsFile.exists()) {
				json.decodeFromString<AppSettings>(settingsFile.readText())
			} else {
				AppSettings()
			}
		} catch (_: Exception) {
			AppSettings()
		}
	}

	private fun saveToDisk(settings: AppSettings) {
		configDir.mkdirs()
		settingsFile.writeText(json.encodeToString(AppSettings.serializer(), settings))
	}

	companion object {
		fun defaultConfigDir(): File {
			val os = System.getProperty("os.name").lowercase()
			return when {
				os.contains("win") -> File(
					System.getenv("APPDATA") ?: System.getProperty("user.home"),
					"Lumen",
				)
				else -> File(
					System.getenv("XDG_CONFIG_HOME")
						?: "${System.getProperty("user.home")}/.config",
					"lumen",
				)
			}
		}
	}
}
