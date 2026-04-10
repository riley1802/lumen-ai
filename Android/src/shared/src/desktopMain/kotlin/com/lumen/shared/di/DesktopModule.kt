package com.lumen.shared.di

import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.engine.OllamaInferenceEngine
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.OllamaModelRepository
import com.lumen.shared.repository.SettingsRepository
import com.lumen.shared.settings.JvmSettingsRepository
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module

val desktopModule = module {
	single<SettingsRepository> {
		JvmSettingsRepository()
	}
	single<InferenceEngine> {
		OllamaInferenceEngine(baseUrlProvider = {
			runBlocking { get<SettingsRepository>().getSettings().ollamaBaseUrl }
		})
	}
	single<ModelRepository> {
		OllamaModelRepository(baseUrlProvider = {
			runBlocking { get<SettingsRepository>().getSettings().ollamaBaseUrl }
		})
	}
}
