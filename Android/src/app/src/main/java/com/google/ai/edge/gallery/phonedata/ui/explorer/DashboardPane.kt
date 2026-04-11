package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.phonedata.sync.ExplorerBucket

@Composable
fun DashboardPane(
	state: DashboardState,
	onReload: (Int) -> Unit,
	modifier: Modifier = Modifier,
) {
	Column(modifier.fillMaxSize().padding(16.dp)) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text("Last ${state.days} days", style = MaterialTheme.typography.titleMedium)
			Spacer(Modifier.weight(1f))
			TextButton(onClick = { onReload(7) }) { Text("7d") }
			TextButton(onClick = { onReload(30) }) { Text("30d") }
			TextButton(onClick = { onReload(90) }) { Text("90d") }
		}
		if (state.isLoading) {
			LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
		}
		state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error) }
		val bySource = state.buckets.groupBy { it.source }
		LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
			items(bySource.entries.toList()) { entry ->
				SourceCard(source = entry.key, buckets = entry.value, days = state.days)
			}
		}
	}
}

@Composable
private fun SourceCard(source: String, buckets: List<ExplorerBucket>, days: Int) {
	val total = buckets.sumOf { it.count }
	val sorted = buckets.sortedBy { it.dayEpochMs }
	val values = buildValuesSeries(sorted, days)
	Card(Modifier.fillMaxWidth()) {
		Column(Modifier.padding(16.dp)) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(source.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
				Spacer(Modifier.weight(1f))
				Text("$total events", style = MaterialTheme.typography.bodyMedium)
			}
			Spacer(Modifier.height(8.dp))
			Sparkline(values = values)
		}
	}
}

private fun buildValuesSeries(sorted: List<ExplorerBucket>, days: Int): List<Long> {
	val dayMs = 24L * 60 * 60 * 1000
	val now = System.currentTimeMillis()
	val start = now - (days - 1) * dayMs
	val buckets = sorted.associate { it.dayEpochMs to it.count }
	return (0 until days).map { i ->
		val dayStart = ((start + i * dayMs) / dayMs) * dayMs
		buckets[dayStart] ?: 0L
	}
}
