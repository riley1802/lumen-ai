package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.gallery.phonedata.pairing.PairingState
import com.google.ai.edge.gallery.phonedata.sync.ExplorerBucket
import com.google.ai.edge.gallery.phonedata.sync.ExplorerEventDto
import com.google.ai.edge.gallery.phonedata.sync.ExplorerSearchHit
import com.google.ai.edge.gallery.phonedata.sync.PhoneDataExplorerClientLike
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class PhoneExplorerUiState(
	val selectedTab: ExplorerTab = ExplorerTab.DASHBOARD,
	val dashboard: DashboardState = DashboardState(),
	val browse: BrowseState = BrowseState(),
	val search: SearchState = SearchState(),
	val ask: AskState = AskState(),
)

enum class ExplorerTab { DASHBOARD, BROWSE, SEARCH, ASK }

data class DashboardState(
	val isLoading: Boolean = false,
	val buckets: List<ExplorerBucket> = emptyList(),
	val days: Int = 30,
	val error: String? = null,
)

data class BrowseState(
	val isLoading: Boolean = false,
	val source: String? = null,
	val rows: List<ExplorerEventDto> = emptyList(),
	val nextCursor: Long? = null,
	val endReached: Boolean = false,
	val error: String? = null,
)

data class SearchState(
	val query: String = "",
	val isLoading: Boolean = false,
	val hits: List<ExplorerSearchHit> = emptyList(),
	val error: String? = null,
)

data class AskState(
	val currentAnswer: String = "",
	val isStreaming: Boolean = false,
	val history: List<AskTurn> = emptyList(),
	val error: String? = null,
)

data class AskTurn(val question: String, val answer: String)

class PhoneExplorerViewModel(
	private val pairingProvider: suspend () -> PairingState?,
	private val client: PhoneDataExplorerClientLike,
) : ViewModel() {

	private val _state = MutableStateFlow(PhoneExplorerUiState())
	val state: StateFlow<PhoneExplorerUiState> = _state.asStateFlow()

	private var searchJob: Job? = null
	private var askJob: Job? = null
	private val json = Json { ignoreUnknownKeys = true }

	fun selectTab(tab: ExplorerTab) {
		_state.update { it.copy(selectedTab = tab) }
	}

	fun loadDashboard(days: Int = _state.value.dashboard.days) {
		viewModelScope.launch {
			val pairing = pairingProvider() ?: return@launch
			_state.update { it.copy(dashboard = it.dashboard.copy(isLoading = true, error = null, days = days)) }
			runCatching { client.aggregate(pairing, days, source = null) }
				.onSuccess { resp ->
					_state.update { it.copy(dashboard = DashboardState(isLoading = false, buckets = resp.buckets, days = days)) }
				}
				.onFailure { e ->
					_state.update { it.copy(dashboard = it.dashboard.copy(isLoading = false, error = e.message ?: "unknown")) }
				}
		}
	}

	fun selectBrowseSource(source: String?) {
		_state.update { it.copy(browse = BrowseState(source = source)) }
		loadBrowseNextPage()
	}

	fun loadBrowseNextPage() {
		if (_state.value.browse.isLoading || _state.value.browse.endReached) return
		viewModelScope.launch {
			val pairing = pairingProvider() ?: return@launch
			_state.update { it.copy(browse = it.browse.copy(isLoading = true, error = null)) }
			runCatching {
				client.listEvents(
					pairing = pairing,
					source = _state.value.browse.source,
					before = _state.value.browse.nextCursor,
					limit = 100,
				)
			}.onSuccess { page ->
				_state.update {
					val merged = it.browse.rows + page.events
					it.copy(
						browse = it.browse.copy(
							isLoading = false,
							rows = merged,
							nextCursor = page.nextBeforeCapturedAtEpochMs,
							endReached = page.nextBeforeCapturedAtEpochMs == null || page.events.isEmpty(),
						),
					)
				}
			}.onFailure { e ->
				_state.update { it.copy(browse = it.browse.copy(isLoading = false, error = e.message ?: "unknown")) }
			}
		}
	}

	fun onSearchQueryChange(query: String) {
		_state.update { it.copy(search = it.search.copy(query = query)) }
		searchJob?.cancel()
		if (query.isBlank()) {
			_state.update { it.copy(search = it.search.copy(hits = emptyList(), isLoading = false)) }
			return
		}
		searchJob = viewModelScope.launch {
			delay(300)
			_state.update { it.copy(search = it.search.copy(isLoading = true, error = null)) }
			val pairing = pairingProvider() ?: return@launch
			runCatching { client.search(pairing, query, source = null, limit = 30) }
				.onSuccess { resp ->
					if (_state.value.search.query == query) {
						_state.update { it.copy(search = it.search.copy(isLoading = false, hits = resp.hits)) }
					}
				}
				.onFailure { e ->
					if (_state.value.search.query == query) {
						_state.update { it.copy(search = it.search.copy(isLoading = false, error = e.message ?: "unknown")) }
					}
				}
		}
	}

	fun ask(question: String) {
		if (question.isBlank() || _state.value.ask.isStreaming) return
		askJob?.cancel()
		askJob = viewModelScope.launch {
			val pairing = pairingProvider() ?: return@launch
			_state.update { it.copy(ask = it.ask.copy(isStreaming = true, currentAnswer = "", error = null)) }
			val sb = StringBuilder()
			runCatching {
				client.ask(pairing, question, source = null, model = "gemma3:4b").collect { line ->
					extractContent(line)?.let {
						sb.append(it)
						_state.update { s -> s.copy(ask = s.ask.copy(currentAnswer = sb.toString())) }
					}
				}
			}.onSuccess {
				_state.update {
					it.copy(ask = it.ask.copy(
						isStreaming = false,
						currentAnswer = "",
						history = it.ask.history + AskTurn(question, sb.toString()),
					))
				}
			}.onFailure { e ->
				_state.update {
					it.copy(ask = it.ask.copy(isStreaming = false, error = e.message ?: "unknown"))
				}
			}
		}
	}

	private fun extractContent(line: String): String? = try {
		val root = json.parseToJsonElement(line).jsonObject
		root["message"]?.jsonObject?.get("content")?.jsonPrimitive?.content
	} catch (_: Exception) {
		null
	}
}
