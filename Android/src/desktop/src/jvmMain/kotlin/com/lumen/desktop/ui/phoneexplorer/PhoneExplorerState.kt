package com.lumen.desktop.ui.phoneexplorer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class DesktopExplorerTab { DASHBOARD, BROWSE, SEARCH, ASK }

data class DesktopAskTurn(val question: String, val answer: String)

class PhoneExplorerState(
	private val client: PhoneExplorerHttpClient,
	private val scope: CoroutineScope,
) {
	var tab by mutableStateOf(DesktopExplorerTab.DASHBOARD)

	// dashboard
	var dashDays by mutableStateOf(30)
	var dashLoading by mutableStateOf(false)
	var dashBuckets by mutableStateOf<List<DBucket>>(emptyList())
	var dashError by mutableStateOf<String?>(null)

	// browse
	var browseSource by mutableStateOf<String?>(null)
	var browseLoading by mutableStateOf(false)
	var browseRows by mutableStateOf<List<DEventDto>>(emptyList())
	var browseCursor by mutableStateOf<Long?>(null)
	var browseEnd by mutableStateOf(false)
	var browseError by mutableStateOf<String?>(null)

	// search
	var searchQuery by mutableStateOf("")
	var searchLoading by mutableStateOf(false)
	var searchHits by mutableStateOf<List<DSearchHit>>(emptyList())
	var searchError by mutableStateOf<String?>(null)
	private var searchJob: Job? = null

	// ask
	var askCurrent by mutableStateOf("")
	var askStreaming by mutableStateOf(false)
	var askHistory by mutableStateOf<List<DesktopAskTurn>>(emptyList())
	var askError by mutableStateOf<String?>(null)
	private var askJob: Job? = null

	private val json = Json { ignoreUnknownKeys = true }

	fun loadDashboard(days: Int = dashDays) {
		scope.launch {
			dashDays = days
			dashLoading = true
			dashError = null
			runCatching { client.aggregate(days, source = null) }
				.onSuccess { dashBuckets = it.buckets }
				.onFailure { dashError = it.message }
			dashLoading = false
		}
	}

	fun selectBrowseSource(source: String?) {
		browseSource = source
		browseRows = emptyList()
		browseCursor = null
		browseEnd = false
		loadBrowseMore()
	}

	fun loadBrowseMore() {
		if (browseLoading || browseEnd) return
		scope.launch {
			browseLoading = true
			browseError = null
			runCatching { client.list(browseSource, browseCursor, limit = 100) }
				.onSuccess { page ->
					browseRows = browseRows + page.events
					browseCursor = page.nextBeforeCapturedAtEpochMs
					browseEnd = page.nextBeforeCapturedAtEpochMs == null || page.events.isEmpty()
				}
				.onFailure { browseError = it.message }
			browseLoading = false
		}
	}

	fun onSearchQueryChange(q: String) {
		searchQuery = q
		searchJob?.cancel()
		if (q.isBlank()) {
			searchHits = emptyList()
			searchLoading = false
			return
		}
		searchJob = scope.launch {
			delay(300)
			searchLoading = true
			searchError = null
			runCatching { client.search(q, source = null, limit = 30) }
				.onSuccess { if (searchQuery == q) searchHits = it.hits }
				.onFailure { if (searchQuery == q) searchError = it.message }
			searchLoading = false
		}
	}

	fun ask(question: String) {
		if (question.isBlank() || askStreaming) return
		askJob?.cancel()
		askJob = scope.launch {
			askStreaming = true
			askCurrent = ""
			askError = null
			val sb = StringBuilder()
			runCatching {
				client.ask(question).collect { line ->
					extractContent(line)?.let {
						sb.append(it)
						askCurrent = sb.toString()
					}
				}
			}.onSuccess {
				askHistory = askHistory + DesktopAskTurn(question, sb.toString())
				askCurrent = ""
			}.onFailure { askError = it.message }
			askStreaming = false
		}
	}

	private fun extractContent(line: String): String? = try {
		json.parseToJsonElement(line).jsonObject["message"]?.jsonObject?.get("content")?.jsonPrimitive?.content
	} catch (_: Exception) {
		null
	}
}
