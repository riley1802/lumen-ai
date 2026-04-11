package com.google.ai.edge.gallery.phonedata

import android.content.Context
import com.google.ai.edge.gallery.phonedata.collectors.SmsCollector
import com.google.ai.edge.gallery.phonedata.discovery.TailscaleDiscovery
import com.google.ai.edge.gallery.phonedata.outbox.OutboxDatabase
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import com.google.ai.edge.gallery.phonedata.sync.NetworkModeController
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClient
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClientLike
import com.google.ai.edge.gallery.phonedata.sync.SyncEngine
import com.google.ai.edge.gallery.phonedata.ui.PhoneDataViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val phoneDataModule = module {

	single { OutboxDatabase.create(get()) }
	single<PendingEventDao> { get<OutboxDatabase>().pendingEventDao() }

	single { PairingStore(get<Context>()) }

	single(named("phonedataKtor")) {
		HttpClient(CIO) {
			install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
		}
	}
	single<PhoneDataSyncClientLike> { PhoneDataSyncClient(get(named("phonedataKtor"))) }

	single { SmsCollector(get<Context>()) }
	// Named qualifier required: Koin erases generics at JVM runtime so Set<Collector>
	// and the pre-existing Set<CustomTask> binding in AppModule would otherwise collide
	// and return each other, crashing ModelManagerViewModel with a ClassCastException.
	single<Set<Collector>>(named("phonedataCollectors")) { setOf(get<SmsCollector>()) }

	single {
		SyncEngine(
			dao = get(),
			client = get(),
			pairingProvider = { get<PairingStore>().read() },
		)
	}

	single { NetworkModeController(get<Context>()) }
	single {
		TailscaleDiscovery(
			cachedHostProvider = { get<PairingStore>().read().host },
			cacheWriter = { /* PairingStore.save handles persistence */ },
			candidateProvider = { listOfNotNull(get<PairingStore>().read().host) },
		)
	}

	viewModel {
		PhoneDataViewModel(
			app = get(),
			pairingStore = get(),
			collectors = get(named("phonedataCollectors")),
			dao = get(),
			syncEngine = get(),
		)
	}
}
