package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.phonedata.sync.ExplorerEventDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SOURCES = listOf(
	null, "sms", "calllog", "contacts", "calendar", "notification",
	"clipboard", "usagestats", "photos", "files", "location",
)

@Composable
fun BrowsePane(
	state: BrowseState,
	onSelectSource: (String?) -> Unit,
	onLoadMore: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val listState = rememberLazyListState()
	LaunchedEffect(listState) {
		snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
			.collect { idx ->
				if (idx != null && idx >= state.rows.size - 5 && !state.isLoading && !state.endReached) {
					onLoadMore()
				}
			}
	}
	Column(modifier.fillMaxSize()) {
		ScrollableTabRow(selectedTabIndex = SOURCES.indexOf(state.source).coerceAtLeast(0)) {
			SOURCES.forEach { src ->
				Tab(
					selected = state.source == src,
					onClick = { onSelectSource(src) },
					text = { Text(src ?: "All") },
				)
			}
		}
		if (state.error != null) {
			Text("Error: ${state.error}", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
		}
		LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
			items(state.rows) { row -> EventRow(row) }
			if (state.isLoading) {
				item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(8.dp)) }
			}
			if (state.endReached && state.rows.isNotEmpty()) {
				item { Text("End of history", Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall) }
			}
		}
	}
}

@Composable
private fun EventRow(e: ExplorerEventDto) {
	Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
		Column(Modifier.padding(12.dp)) {
			Row {
				Text(e.source, style = MaterialTheme.typography.labelMedium)
				Spacer(Modifier.weight(1f))
				Text(formatTime(e.capturedAtEpochMs), style = MaterialTheme.typography.labelSmall)
			}
			Spacer(Modifier.height(4.dp))
			Text(
				e.payload.entries.take(4).joinToString("  ") { "${it.key}=${it.value.take(40)}" },
				style = MaterialTheme.typography.bodySmall,
				fontFamily = FontFamily.Monospace,
			)
		}
	}
}

private val TIME_FMT = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
private fun formatTime(ms: Long) = TIME_FMT.format(Date(ms))
