package com.lumen.shared.settings

import com.lumen.shared.data.AppSettings
import com.lumen.shared.data.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JvmSettingsRepositoryTest {
	private val testDir = File(System.getProperty("java.io.tmpdir"), "lumen-test-${System.nanoTime()}")
	private val repo = JvmSettingsRepository(testDir)

	@AfterTest
	fun cleanup() {
		testDir.deleteRecursively()
	}

	@Test
	fun getSettings_returnsDefaults_whenNoFileExists() = runTest {
		val settings = repo.getSettings()
		assertEquals(AppTheme.SYSTEM, settings.theme)
		assertEquals("http://localhost:11434", settings.ollamaBaseUrl)
	}

	@Test
	fun updateSettings_persistsAndEmits() = runTest {
		val updated = AppSettings(theme = AppTheme.DARK, ollamaBaseUrl = "http://localhost:9999")
		repo.updateSettings(updated)
		val loaded = repo.getSettings()
		assertEquals(AppTheme.DARK, loaded.theme)
		assertEquals("http://localhost:9999", loaded.ollamaBaseUrl)
	}

	@Test
	fun settingsFlow_emitsUpdates() = runTest {
		val initial = repo.settings.first()
		assertEquals(AppTheme.SYSTEM, initial.theme)
		repo.updateSettings(AppSettings(theme = AppTheme.LIGHT))
		val updated = repo.settings.first()
		assertEquals(AppTheme.LIGHT, updated.theme)
	}
}
