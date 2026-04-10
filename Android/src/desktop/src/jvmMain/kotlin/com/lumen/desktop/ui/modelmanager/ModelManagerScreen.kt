package com.lumen.desktop.ui.modelmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.repository.ModelInfo
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.PullProgress
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun ModelManagerScreen(onBack: () -> Unit) {
	val repository: ModelRepository = koinInject()
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var models by remember { mutableStateOf(emptyList<ModelInfo>()) }
	var isLoading by remember { mutableStateOf(true) }
	var pullModelName by remember { mutableStateOf("") }
	var pullProgress by remember { mutableStateOf<Map<String, PullProgress>>(emptyMap()) }
	var benchmarkResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
	var showDeleteDialog by remember { mutableStateOf<String?>(null) }

	LaunchedEffect(Unit) {
		try {
			models = repository.listModels()
		} catch (_: Exception) { }
		isLoading = false
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Model Manager", showBack = true, onBack = onBack) {
			Text(
				"${models.size} models",
				style = MaterialTheme.typography.bodySmall,
				color = LumenColors.Outline,
			)
		}

		Row(
			Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = pullModelName,
				onValueChange = { pullModelName = it },
				modifier = Modifier.weight(1f),
				placeholder = { Text("Model name (e.g. gemma3:4b)") },
				singleLine = true,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
			)
			Button(
				onClick = {
					val name = pullModelName.trim()
					if (name.isNotBlank()) {
						coroutineScope.launch {
							repository.pullModel(name).collect { progress ->
								pullProgress = pullProgress + (name to progress)
								if (progress is PullProgress.Done) {
									models = repository.listModels()
									pullModelName = ""
								}
							}
						}
					}
				},
				enabled = pullModelName.isNotBlank(),
				colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
			) {
				Text("Pull")
			}
		}

		pullProgress.forEach { (name, progress) ->
			if (progress is PullProgress.Downloading) {
				Row(
					Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Text(
						"Pulling $name\u2026",
						style = MaterialTheme.typography.bodySmall,
						color = LumenColors.Outline,
						modifier = Modifier.width(200.dp),
					)
					LinearProgressIndicator(
						progress = { progress.completed.toFloat() / progress.total.coerceAtLeast(1) },
						modifier = Modifier.weight(1f).height(4.dp),
						color = LumenColors.Primary,
						trackColor = LumenColors.SurfaceContainerHigh,
					)
				}
			}
		}

		HorizontalDivider(color = LumenColors.SurfaceContainerHigh, modifier = Modifier.padding(vertical = 8.dp))

		if (isLoading) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				CircularProgressIndicator(color = LumenColors.Primary)
			}
		} else if (models.isEmpty()) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				Text(
					"No models found.\nMake sure Ollama is running and pull a model above.",
					style = MaterialTheme.typography.bodyMedium,
					color = LumenColors.Outline,
					textAlign = TextAlign.Center,
				)
			}
		} else {
			LazyColumn(
				Modifier.fillMaxSize().padding(horizontal = 24.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(models, key = { it.name }) { model ->
					ManagerModelCard(
						model = model,
						benchmarkResult = benchmarkResults[model.name],
						onDelete = { showDeleteDialog = model.name },
						onBenchmark = {
							coroutineScope.launch {
								benchmarkResults = benchmarkResults + (model.name to "Running\u2026")
								try {
									val start = System.nanoTime()
									var tokenCount = 0
									engine.chat(
										listOf(ConversationMessage.user("Write a short paragraph about artificial intelligence.")),
										InferenceConfig(modelName = model.name, maxTokens = 100),
									).collect { tokenCount++ }
									val elapsed = (System.nanoTime() - start) / 1_000_000_000.0
									val tokPerSec = if (elapsed > 0) tokenCount / elapsed else 0.0
									benchmarkResults = benchmarkResults + (model.name to "%.1f tok/s (%d tokens in %.1fs)".format(tokPerSec, tokenCount, elapsed))
								} catch (e: Exception) {
									benchmarkResults = benchmarkResults + (model.name to "Error: ${e.message}")
								}
							}
						},
					)
				}
				item { Spacer(Modifier.height(24.dp)) }
			}
		}
	}

	if (showDeleteDialog != null) {
		AlertDialog(
			onDismissRequest = { showDeleteDialog = null },
			title = { Text("Delete model?") },
			text = { Text("Are you sure you want to delete ${showDeleteDialog}? This cannot be undone.") },
			confirmButton = {
				TextButton(onClick = {
					val name = showDeleteDialog!!
					showDeleteDialog = null
					coroutineScope.launch {
						try {
							repository.deleteModel(name)
							models = repository.listModels()
						} catch (_: Exception) { }
					}
				}) {
					Text("Delete", color = LumenColors.IconRedStart)
				}
			},
			dismissButton = {
				TextButton(onClick = { showDeleteDialog = null }) {
					Text("Cancel")
				}
			},
		)
	}
}

@Composable
private fun ManagerModelCard(
	model: ModelInfo,
	benchmarkResult: String?,
	onDelete: () -> Unit,
	onBenchmark: () -> Unit,
) {
	Column(
		Modifier
			.fillMaxWidth()
			.background(LumenColors.SurfaceContainer, RoundedCornerShape(12.dp))
			.padding(14.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Box(Modifier.size(10.dp).background(LumenColors.StatusReady, CircleShape))
			Spacer(Modifier.width(12.dp))
			Column(Modifier.weight(1f)) {
				Text(model.name, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Text(
					"%.1f GB".format(model.sizeBytes / 1_000_000_000.0),
					style = MaterialTheme.typography.bodySmall,
					color = LumenColors.Outline,
				)
			}
			OutlinedButton(
				onClick = onBenchmark,
				shape = RoundedCornerShape(6.dp),
				contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
			) {
				Text("Benchmark", style = MaterialTheme.typography.bodySmall, color = LumenColors.Primary)
			}
			Spacer(Modifier.width(8.dp))
			IconButton(onClick = onDelete) {
				Icon(Icons.Default.Delete, contentDescription = "Delete", tint = LumenColors.IconRedStart)
			}
		}
		if (benchmarkResult != null) {
			Spacer(Modifier.height(8.dp))
			Text(
				benchmarkResult,
				style = MaterialTheme.typography.bodySmall,
				color = if (benchmarkResult.startsWith("Error")) LumenColors.IconRedStart else LumenColors.StatusReady,
			)
		}
	}
}
