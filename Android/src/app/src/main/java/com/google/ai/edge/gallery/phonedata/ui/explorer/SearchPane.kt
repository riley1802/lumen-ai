package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.phonedata.sync.ExplorerSearchHit

@Composable
fun SearchPane(
	state: SearchState,
	onQueryChange: (String) -> Unit,
	modifier: Modifier = Modifier,
) {
	Column(modifier.fillMaxSize().padding(16.dp)) {
		OutlinedTextField(
			value = state.query,
			onValueChange = onQueryChange,
			modifier = Modifier.fillMaxWidth(),
			label = { Text("Ask about anything: 'dinner plans', 'package from amazon'…") },
			leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
			singleLine = true,
		)
		if (state.isLoading) {
			LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
		}
		state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error) }
		LazyColumn(
			modifier = Modifier.padding(top = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			items(state.hits) { hit -> SearchHitRow(hit) }
		}
	}
}

@Composable
private fun SearchHitRow(hit: ExplorerSearchHit) {
	val source = hit.sourceConversationId.removePrefix("phone:").substringBefore(":")
	Card(Modifier.fillMaxWidth()) {
		Column(Modifier.padding(12.dp)) {
			Text(source, style = MaterialTheme.typography.labelMedium)
			Spacer(Modifier.height(4.dp))
			Text(hit.content, style = MaterialTheme.typography.bodyMedium)
		}
	}
}
