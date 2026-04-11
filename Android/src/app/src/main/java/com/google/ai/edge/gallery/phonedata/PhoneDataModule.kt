package com.google.ai.edge.gallery.phonedata

import android.content.Context
import com.google.ai.edge.gallery.phonedata.collectors.CallLogCollector
import com.google.ai.edge.gallery.phonedata.collectors.CalendarCollector
import com.google.ai.edge.gallery.phonedata.collectors.ClipboardCollector
import com.google.ai.edge.gallery.phonedata.collectors.ContactsCollector
import com.google.ai.edge.gallery.phonedata.collectors.FilesCollector
import com.google.ai.edge.gallery.phonedata.collectors.LocationCollector
import com.google.ai.edge.gallery.phonedata.collectors.NotificationCollector
import com.google.ai.edge.gallery.phonedata.collectors.PhotosMetadataCollector
import com.google.ai.edge.gallery.phonedata.collectors.SmsCollector
import com.google.ai.edge.gallery.phonedata.collectors.UsageStatsCollector
import com.google.ai.edge.gallery.phonedata.discovery.TailscaleDiscovery
import com.google.ai.edge.gallery.phonedata.outbox.OutboxDatabase
import com.google.ai.edge.gallery.phonedata.outbox.PendingEventDao
import com.google.ai.edge.gallery.phonedata.pairing.PairingStore
import com.google.ai.edge.gallery.phonedata.sync.NetworkModeController
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataController
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataExplorerClient
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataExplorerClientLike
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClient
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataSyncClientLike
import com.google.ai.edge.gallery.phonedata.sync.SyncEngine
import com.google.ai.edge.gallery.phonedata.ui.PhoneDataViewModel
import com.google.ai.edge.gallery.phonedata.ui.explorer.PhoneExplorerViewModel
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
	single<PhoneDataExplorerClientLike> { PhoneDataExplorerClient(http = get(named("phonedataKtor"))) }

	single { SmsCollector(get<Context>()) }
	single { CallLogCollector(get<Context>()) }
	single { ContactsCollector(get<Context>()) }
	single { CalendarCollector(get<Context>()) }
	single { PhotosMetadataCollector(get<Context>()) }
	single { FilesCollector(get<Context>()) }
	single { NotificationCollector(get<Context>()) }
	single { UsageStatsCollector(get<Context>()) }
	single { ClipboardCollector(get<Context>()) }
	single { LocationCollector(get<Context>()) }
	// Named qualifier required: Koin erases generics at JVM runtime so Set<Collector>
	// and the pre-existing Set<CustomTask> binding in AppModule would otherwise collide
	// and return each other, crashing ModelManagerViewModel with a ClassCastException.
	single<Set<Collector>>(named("phonedataCollectors")) {
		setOf(
			get<SmsCollector>(),
			get<CallLogCollector>(),
			get<ContactsCollector>(),
			get<CalendarCollector>(),
			get<PhotosMetadataCollector>(),
			get<FilesCollector>(),
			get<NotificationCollector>(),
			get<UsageStatsCollector>(),
			get<ClipboardCollector>(),
			get<LocationCollector>(),
		)
	}

	single {
		SyncEngine(
			dao = get(),
			client = get(),
			pairingProvider = { get<PairingStore>().read() },
		)
	}

	single { NetworkModeController(get<Context>()) }
	single {
		PhoneDataController(
			context = get<Context>(),
			networkMode = get(),
			pairingStore = get(),
		)
	}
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
			controller = get(),
		)
	}

	viewModel {
		PhoneExplorerViewModel(
			pairingProvider = { get<PairingStore>().read() },
			client = get(),
		)
	}
}
