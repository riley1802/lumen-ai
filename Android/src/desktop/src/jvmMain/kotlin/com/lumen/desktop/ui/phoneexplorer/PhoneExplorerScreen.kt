package com.lumen.desktop.ui.phoneexplorer

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.theme.LumenColors
import kotlinx.coroutines.flow.collect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DESKTOP_SOURCES = listOf(
	null, "sms", "calllog", "contacts", "calendar", "notification",
	"clipboard", "usagestats", "photos", "files", "location",
)

@Composable
fun PhoneExplorerScreen(onBack: () -> Unit) {
	val pairing = remember { loadPhoneExplorerPairing() }
	if (pairing == null) {
		UnpairedState(onBack)
		return
	}
	val scope = rememberCoroutineScope()
	val client = remember { PhoneExplorerHttpClient(pairing) }
	val state = remember { PhoneExplorerState(client, scope) }

	LaunchedEffect(Unit) { state.loadDashboard() }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		Row(
			Modifier.fillMaxWidth().padding(16.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			IconButton(onClick = onBack) {
				Icon(
					Icons.AutoMirrored.Filled.ArrowBack,
					contentDescription = "Back",
					tint = LumenColors.OnBackground,
				)
			}
			Spacer(Modifier.width(8.dp))
			Text(
				"Phone Explorer",
				style = MaterialTheme.typography.headlineSmall,
				color = LumenColors.OnBackground,
			)
		}
		Row(Modifier.fillMaxSize()) {
			TabRail(state)
			Box(Modifier.fillMaxSize().padding(24.dp)) {
				when (state.tab) {
					DesktopExplorerTab.DASHBOARD -> DashboardPaneDesktop(state)
					DesktopExplorerTab.BROWSE -> BrowsePaneDesktop(state)
					DesktopExplorerTab.SEARCH -> SearchPaneDesktop(state)
					DesktopExplorerTab.ASK -> AskPaneDesktop(state)
				}
			}
		}
	}
}

@Composable
private fun TabRail(state: PhoneExplorerState) {
	NavigationRail(containerColor = LumenColors.SurfaceContainer) {
		DesktopExplorerTab.values().forEach { t ->
			NavigationRailItem(
				selected = state.tab == t,
				onClick = {
					state.tab = t
					if (t == DesktopExplorerTab.BROWSE && state.browseRows.isEmpty()) {
						state.selectBrowseSource(null)
					}
				},
				icon = { Text(t.name.take(1)) },
				label = { Text(t.name.lowercase().replaceFirstChar { it.uppercase() }) },
			)
		}
	}
}

@Composable
private fun UnpairedState(onBack: () -> Unit) {
	Column(
		Modifier.fillMaxSize().background(LumenColors.Background).padding(32.dp),
	) {
		IconButton(onClick = onBack) {
			Icon(
				Icons.AutoMirrored.Filled.ArrowBack,
				contentDescription = "Back",
				tint = LumenColors.OnBackground,
			)
		}
		Spacer(Modifier.height(12.dp))
		Text(
			"Not paired",
			style = MaterialTheme.typography.headlineMedium,
			color = LumenColors.OnBackground,
		)
		Spacer(Modifier.height(8.dp))
		Text(
			"Set LUMEN_HOST, LUMEN_PORT, and LUMEN_TOKEN env vars, or drop a pairing.json at ~/.lumen/pairing.json",
			color = LumenColors.OnSurfaceVariant,
		)
	}
}

@Composable
private fun DashboardPaneDesktop(state: PhoneExplorerState) {
	Column(Modifier.fillMaxSize()) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(
				"Last ${state.dashDays} days",
				style = MaterialTheme.typography.headlineSmall,
				color = LumenColors.OnBackground,
			)
			Spacer(Modifier.weight(1f))
			TextButton(onClick = { state.loadDashboard(7) }) { Text("7d") }
			TextButton(onClick = { state.loadDashboard(30) }) { Text("30d") }
			TextButton(onClick = { state.loadDashboard(90) }) { Text("90d") }
		}
		if (state.dashLoading) {
			LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
		}
		state.dashError?.let {
			Text("Error: $it", color = MaterialTheme.colorScheme.error)
		}
		val bySource = state.dashBuckets.groupBy { it.source }
		LazyVerticalGrid(
			columns = GridCells.Adaptive(minSize = 360.dp),
			verticalArrangement = Arrangement.spacedBy(16.dp),
			horizontalArrangement = Arrangement.spacedBy(16.dp),
			modifier = Modifier.padding(top = 16.dp),
		) {
			items(bySource.entries.toList()) { entry ->
				DesktopSourceCard(entry.key, entry.value, state.dashDays)
			}
		}
	}
}

@Composable
private fun DesktopSourceCard(source: String, buckets: List<DBucket>, days: Int) {
	val total = buckets.sumOf { it.count }
	val series = buildSeries(buckets.sortedBy { it.dayEpochMs }, days)
	Card(Modifier.fillMaxWidth()) {
		Column(Modifier.padding(20.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(
					source.replaceFirstChar { it.uppercase() },
					style = MaterialTheme.typography.titleLarge,
					color = LumenColors.OnBackground,
				)
				Spacer(Modifier.weight(1f))
				Text(
					"$total",
					style = MaterialTheme.typography.headlineSmall,
					color = LumenColors.Primary,
				)
			}
			Spacer(Modifier.height(12.dp))
			DesktopSparkline(values = series)
		}
	}
}

private fun buildSeries(sorted: List<DBucket>, days: Int): List<Long> {
	val dayMs = 24L * 60 * 60 * 1000
	val now = System.currentTimeMillis()
	val start = now - (days - 1) * dayMs
	val map = sorted.associate { it.dayEpochMs to it.count }
	return (0 until days).map { i ->
		val dayStart = ((start + i * dayMs) / dayMs) * dayMs
		map[dayStart] ?: 0L
	}
}

@Composable
private fun BrowsePaneDesktop(state: PhoneExplorerState) {
	val listState = rememberLazyListState()
	LaunchedEffect(listState) {
		snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
			.collect { idx ->
				if (idx != null && idx >= state.browseRows.size - 5 && !state.browseLoading && !state.browseEnd) {
					state.loadBrowseMore()
				}
			}
	}
	Column(Modifier.fillMaxSize()) {
		Row(
			Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			DESKTOP_SOURCES.forEach { src ->
				FilterChip(
					selected = state.browseSource == src,
					onClick = { state.selectBrowseSource(src) },
					label = { Text(src ?: "All") },
				)
			}
		}
		state.browseError?.let {
			Text("Error: $it", color = MaterialTheme.colorScheme.error)
		}
		LazyColumn(
			state = listState,
			modifier = Modifier.fillMaxSize(),
			verticalArrangement = Arrangement.spacedBy(6.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(state.browseRows) { row ->
				Card(Modifier.fillMaxWidth()) {
					Column(Modifier.padding(16.dp)) {
						Row {
							Text(
								row.source,
								style = MaterialTheme.typography.labelMedium,
								color = LumenColors.Primary,
							)
							Spacer(Modifier.weight(1f))
							Text(
								formatDesktop(row.capturedAtEpochMs),
								style = MaterialTheme.typography.labelSmall,
								color = LumenColors.OnSurfaceVariant,
							)
						}
						Spacer(Modifier.height(6.dp))
						Text(
							row.payload.entries.take(6).joinToString("  ") { "${it.key}=${it.value.take(60)}" },
							style = MaterialTheme.typography.bodySmall,
							color = LumenColors.OnBackground,
						)
					}
				}
			}
			if (state.browseLoading) {
				item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
			}
			if (state.browseEnd && state.browseRows.isNotEmpty()) {
				item {
					Text(
						"End of history",
						Modifier.padding(16.dp),
						color = LumenColors.OnSurfaceVariant,
					)
				}
			}
		}
	}
}

private val DESKTOP_TIME_FMT = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
private fun formatDesktop(ms: Long) = DESKTOP_TIME_FMT.format(Date(ms))

@Composable
private fun SearchPaneDesktop(state: PhoneExplorerState) {
	Column(Modifier.fillMaxSize()) {
		OutlinedTextField(
			value = state.searchQuery,
			onValueChange = state::onSearchQueryChange,
			modifier = Modifier.fillMaxWidth(),
			label = { Text("Ask about anything: 'dinner plans', 'package from amazon'\u2026") },
			leadingIcon = { Icon(Icons.Filled.Search, null) },
			singleLine = true,
		)
		if (state.searchLoading) {
			LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
		}
		state.searchError?.let {
			Text("Error: $it", color = MaterialTheme.colorScheme.error)
		}
		LazyColumn(
			modifier = Modifier.fillMaxSize().padding(top = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			items(state.searchHits) { hit ->
				val source = hit.sourceConversationId.removePrefix("phone:").substringBefore(":")
				Card(Modifier.fillMaxWidth()) {
					Column(Modifier.padding(16.dp)) {
						Text(
							source,
							style = MaterialTheme.typography.labelMedium,
							color = LumenColors.Primary,
						)
						Spacer(Modifier.height(6.dp))
						Text(
							hit.content,
							style = MaterialTheme.typography.bodyLarge,
							color = LumenColors.OnBackground,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun AskPaneDesktop(state: PhoneExplorerState) {
	var draft by remember { mutableStateOf("") }
	Column(Modifier.fillMaxSize()) {
		LazyColumn(
			modifier = Modifier.fillMaxWidth().weight(1f),
			verticalArrangement = Arrangement.spacedBy(12.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(state.askHistory) { turn ->
				DesktopBubble(turn.question, isUser = true)
				Spacer(Modifier.height(6.dp))
				DesktopBubble(turn.answer, isUser = false)
			}
			if (state.askStreaming) {
				item { DesktopBubble(state.askCurrent.ifBlank { "\u2026" }, isUser = false) }
			}
		}
		state.askError?.let {
			Text("Error: $it", color = MaterialTheme.colorScheme.error)
		}
		Row(
			Modifier.fillMaxWidth().padding(top = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			OutlinedTextField(
				value = draft,
				onValueChange = { draft = it },
				modifier = Modifier.weight(1f),
				placeholder = { Text("Ask about your phone data\u2026") },
				maxLines = 5,
			)
			Spacer(Modifier.width(12.dp))
			IconButton(
				onClick = {
					if (draft.isNotBlank()) {
						state.ask(draft)
						draft = ""
					}
				},
				enabled = !state.askStreaming,
			) {
				Icon(
					Icons.AutoMirrored.Filled.Send,
					contentDescription = "Ask",
					tint = if (!state.askStreaming) LumenColors.Primary else LumenColors.Outline,
				)
			}
		}
	}
}

@Composable
private fun DesktopBubble(text: String, isUser: Boolean) {
	val bg = if (isUser) LumenColors.UserBubble else LumenColors.AssistantBubble
	val fg = if (isUser) LumenColors.UserBubbleText else LumenColors.AssistantBubbleText
	Surface(color = bg, shape = MaterialTheme.shapes.large) {
		Text(
			text = text,
			modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
			style = MaterialTheme.typography.bodyLarge,
			color = fg,
		)
	}
}
