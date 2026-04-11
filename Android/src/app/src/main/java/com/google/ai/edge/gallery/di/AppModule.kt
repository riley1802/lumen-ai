/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.ai.edge.gallery.di

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.dataStoreFile
import com.google.ai.edge.gallery.AppLifecycleProvider
import com.google.ai.edge.gallery.BenchmarkResultsSerializer
import com.google.ai.edge.gallery.CutoutsSerializer
import com.google.ai.edge.gallery.GalleryLifecycleProvider
import com.google.ai.edge.gallery.SettingsSerializer
import com.google.ai.edge.gallery.SkillsSerializer
import com.google.ai.edge.gallery.UserDataSerializer
import com.google.ai.edge.gallery.customtasks.agentchat.AgentChatTask
import com.google.ai.edge.gallery.customtasks.common.CustomTask
import com.google.ai.edge.gallery.customtasks.examplecustomtask.ExampleCustomTaskViewModel
import com.google.ai.edge.gallery.customtasks.gardenlab.GardenLabTask
import com.google.ai.edge.gallery.customtasks.gardenlab.GardenLabViewModel
import com.google.ai.edge.gallery.customtasks.mobileactions.MobileActionsTask
import com.google.ai.edge.gallery.customtasks.mobileactions.MobileActionsViewModel
import com.google.ai.edge.gallery.customtasks.agentchat.SkillManagerViewModel
import com.google.ai.edge.gallery.customtasks.tinygarden.TinyGardenTask
import com.google.ai.edge.gallery.customtasks.tinygarden.TinyGardenViewModel
import com.google.ai.edge.gallery.data.DataStoreRepository
import com.google.ai.edge.gallery.data.DefaultDataStoreRepository
import com.google.ai.edge.gallery.data.DefaultDownloadRepository
import com.google.ai.edge.gallery.data.DownloadRepository
import com.google.ai.edge.gallery.proto.BenchmarkResults
import com.google.ai.edge.gallery.proto.CutoutCollection
import com.google.ai.edge.gallery.proto.Settings
import com.google.ai.edge.gallery.proto.Skills
import com.google.ai.edge.gallery.proto.UserData
import com.google.ai.edge.gallery.ui.benchmark.BenchmarkViewModel
import com.google.ai.edge.gallery.ui.common.textandvoiceinput.HoldToDictateViewModel
import com.google.ai.edge.gallery.ui.common.tos.TosViewModel
import com.google.ai.edge.gallery.ui.llmchat.LlmAskAudioTask
import com.google.ai.edge.gallery.ui.llmchat.LlmAskAudioViewModel
import com.google.ai.edge.gallery.ui.llmchat.LlmAskImageTask
import com.google.ai.edge.gallery.ui.llmchat.LlmAskImageViewModel
import com.google.ai.edge.gallery.ui.llmchat.LlmChatTask
import com.google.ai.edge.gallery.ui.llmchat.LlmChatViewModel
import com.google.ai.edge.gallery.ui.llmsingleturn.LlmSingleTurnTask
import com.google.ai.edge.gallery.ui.llmsingleturn.LlmSingleTurnViewModel
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val appModule = module {

	// DataStores (named qualifiers required — Koin erases generics and can't distinguish DataStore<Settings> from DataStore<Skills> etc.)
	single(named("settings")) {
		val context: Context = get()
		DataStoreFactory.create(
			serializer = SettingsSerializer,
			produceFile = { context.dataStoreFile("settings.pb") },
		)
	}

	single(named("cutouts")) {
		val context: Context = get()
		DataStoreFactory.create(
			serializer = CutoutsSerializer,
			produceFile = { context.dataStoreFile("cutouts.pb") },
		)
	}

	single(named("userData")) {
		val context: Context = get()
		DataStoreFactory.create(
			serializer = UserDataSerializer,
			produceFile = { context.dataStoreFile("user_data.pb") },
		)
	}

	single(named("benchmarkResults")) {
		val context: Context = get()
		DataStoreFactory.create(
			serializer = BenchmarkResultsSerializer,
			produceFile = { context.dataStoreFile("benchmark_results.pb") },
		)
	}

	single(named("skills")) {
		val context: Context = get()
		DataStoreFactory.create(
			serializer = SkillsSerializer,
			produceFile = { context.dataStoreFile("skills.pb") },
		)
	}

	// AppLifecycleProvider
	single<AppLifecycleProvider> { GalleryLifecycleProvider() }

	// DataStoreRepository
	single<DataStoreRepository> {
		DefaultDataStoreRepository(
			get(named("settings")),
			get(named("userData")),
			get(named("cutouts")),
			get(named("benchmarkResults")),
			get(named("skills")),
		)
	}

	// DownloadRepository
	single<DownloadRepository> {
		DefaultDownloadRepository(get(), get())
	}

	// CustomTask set (replaces Hilt @IntoSet multibinding)
	single<Set<CustomTask>> {
		setOf(
			LlmChatTask(),
			LlmAskImageTask(),
			LlmAskAudioTask(),
			LlmSingleTurnTask(),
			TinyGardenTask(),
			GardenLabTask(),
			MobileActionsTask(),
			AgentChatTask(),
		)
	}

	// ViewModels
	viewModel { ModelManagerViewModel(get(), get(), get(), get(), get()) }
	viewModel { BenchmarkViewModel(get(), get()) }
	viewModel { TosViewModel(get()) }
	viewModel { HoldToDictateViewModel(get()) }
	viewModel { LlmChatViewModel() }
	viewModel { LlmAskImageViewModel() }
	viewModel { LlmAskAudioViewModel() }
	viewModel { LlmSingleTurnViewModel() }
	viewModel { ExampleCustomTaskViewModel() }
	viewModel { TinyGardenViewModel(get(), get()) }
	viewModel { GardenLabViewModel(get()) }
	viewModel { MobileActionsViewModel(get()) }
	viewModel { SkillManagerViewModel(get(), get()) }
}
