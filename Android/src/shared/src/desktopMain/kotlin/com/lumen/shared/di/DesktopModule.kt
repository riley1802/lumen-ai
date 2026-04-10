package com.lumen.shared.di

import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.engine.OllamaInferenceEngine
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.OllamaModelRepository
import org.koin.dsl.module

val desktopModule = module {
	single<InferenceEngine> {
		OllamaInferenceEngine(baseUrl = "http://localhost:11434")
	}
	single<ModelRepository> {
		OllamaModelRepository(baseUrl = "http://localhost:11434")
	}
}
