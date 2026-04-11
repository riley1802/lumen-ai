package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AskPane(
	state: AskState,
	onAsk: (String) -> Unit,
	modifier: Modifier = Modifier,
) {
	var draft by remember { mutableStateOf("") }
	Column(modifier.fillMaxSize()) {
		LazyColumn(
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			items(state.history) { turn ->
				Bubble(text = turn.question, isUser = true)
				Bubble(text = turn.answer, isUser = false)
			}
			if (state.isStreaming) {
				item { Bubble(text = state.currentAnswer.ifBlank { "…" }, isUser = false) }
			}
		}
		state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
		Row(
			modifier = Modifier.fillMaxWidth().padding(16.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			OutlinedTextField(
				value = draft,
				onValueChange = { draft = it },
				modifier = Modifier.weight(1f),
				placeholder = { Text("Ask about your phone data…") },
				singleLine = false,
				maxLines = 4,
			)
			Spacer(Modifier.width(8.dp))
			IconButton(
				onClick = {
					if (draft.isNotBlank()) {
						onAsk(draft)
						draft = ""
					}
				},
				enabled = !state.isStreaming,
			) {
				Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Ask")
			}
		}
	}
}

@Composable
private fun Bubble(text: String, isUser: Boolean) {
	val bg = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
	Surface(color = bg, shape = MaterialTheme.shapes.medium) {
		Text(
			text = text,
			modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
			color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
		)
	}
}
