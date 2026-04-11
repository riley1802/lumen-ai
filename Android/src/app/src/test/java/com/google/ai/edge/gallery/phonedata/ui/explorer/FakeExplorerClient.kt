package com.google.ai.edge.gallery.phonedata.ui.explorer

import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import com.google.ai.edge.gallery.phonedata.sync.ExplorerAggregateResponse
import com.google.ai.edge.gallery.phonedata.sync.ExplorerEventsPage
import com.google.ai.edge.gallery.phonedata.sync.ExplorerSearchResponse
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataExplorerClientLike
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

class FakeExplorerClient(
	private val aggregateResponse: ExplorerAggregateResponse = ExplorerAggregateResponse(emptyList(), 0L, 0L),
	private val searchResponse: ExplorerSearchResponse = ExplorerSearchResponse(emptyList(), ""),
	private val eventsPage: ExplorerEventsPage = ExplorerEventsPage(events = emptyList(), nextBeforeCapturedAtEpochMs = null),
	private val askLines: List<String> = emptyList(),
	private val throwOn: String? = null,
) : PhoneDataExplorerClientLike {
	override suspend fun listEvents(pairing: PairingState, source: String?, before: Long?, limit: Int): ExplorerEventsPage {
		if (throwOn == "listEvents") throw java.io.IOException("fake network error")
		return eventsPage
	}
	override suspend fun aggregate(pairing: PairingState, days: Int, source: String?): ExplorerAggregateResponse {
		if (throwOn == "aggregate") throw java.io.IOException("fake network error")
		return aggregateResponse
	}
	override suspend fun search(pairing: PairingState, query: String, source: String?, limit: Int): ExplorerSearchResponse {
		if (throwOn == "search") throw java.io.IOException("fake network error")
		return searchResponse
	}
	override fun ask(pairing: PairingState, question: String, source: String?, model: String): Flow<String> =
		if (throwOn == "ask") flow { throw java.io.IOException("fake stream error") }
		else flowOf(*askLines.toTypedArray())
}
