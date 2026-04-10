package com.lumen.desktop.ui.modellist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.common.TaskIcon
import com.lumen.desktop.ui.navigation.ALL_TASKS
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.repository.ModelInfo
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.PullProgress
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun ModelListScreen(
	taskId: String,
	onModelSelected: (String) -> Unit,
	onBack: () -> Unit,
) {
	val repository: ModelRepository = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val taskDef = remember { ALL_TASKS.find { it.id == taskId } }

	var downloadedModels by remember { mutableStateOf(emptyList<ModelInfo>()) }
	var isLoading by remember { mutableStateOf(true) }
	var pullProgress by remember { mutableStateOf<Map<String, PullProgress>>(emptyMap()) }

	LaunchedEffect(Unit) {
		try {
			downloadedModels = repository.listModels()
		} catch (_: Exception) {
		} finally {
			isLoading = false
		}
	}

	val displayModels = remember(downloadedModels, taskDef) {
		val downloadedNames = downloadedModels.map { it.name }.toSet()
		val recommended = taskDef?.recommendedModels ?: emptyList()

		recommended.map { name ->
			val downloaded = downloadedModels.find { it.name == name }
			ModelInfo(
				name = name,
				sizeBytes = downloaded?.sizeBytes ?: 0L,
				isDownloaded = name in downloadedNames,
				family = downloaded?.family ?: "",
			)
		} + downloadedModels.filter { it.name !in recommended.toSet() }
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = taskDef?.title ?: taskId, showBack = true, onBack = onBack)

		if (taskDef != null) {
			Row(
				Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(12.dp),
			) {
				TaskIcon(emoji = taskDef.iconEmoji, gradient = taskDef.iconGradient, size = 48)
				Column {
					Text(taskDef.title, style = MaterialTheme.typography.titleLarge, color = LumenColors.OnBackground)
					Text(taskDef.description, style = MaterialTheme.typography.bodyMedium, color = LumenColors.OnSurfaceVariant)
				}
			}
		}

		Spacer(Modifier.height(8.dp))
		Text(
			"Recommended models",
			style = MaterialTheme.typography.labelLarge,
			color = LumenColors.Outline,
			modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
		)

		if (isLoading) {
			Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				CircularProgressIndicator(color = LumenColors.Primary)
			}
		} else {
			LazyColumn(
				Modifier.fillMaxSize().padding(horizontal = 24.dp),
				verticalArrangement = Arrangement.spacedBy(10.dp),
			) {
				items(displayModels, key = { it.name }) { model ->
					ModelCard(
						model = model,
						pullProgress = pullProgress[model.name],
						onUse = { onModelSelected(model.name) },
						onPull = {
							coroutineScope.launch {
								repository.pullModel(model.name).collect { progress ->
									pullProgress = pullProgress + (model.name to progress)
									if (progress is PullProgress.Done) {
										downloadedModels = repository.listModels()
									}
								}
							}
						},
					)
				}
				item { Spacer(Modifier.height(24.dp)) }
			}
		}
	}
}

@Composable
private fun ModelCard(
	model: ModelInfo,
	pullProgress: PullProgress?,
	onUse: () -> Unit,
	onPull: () -> Unit,
) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.background(LumenColors.SurfaceContainer, RoundedCornerShape(12.dp))
			.then(if (model.isDownloaded) Modifier.clickable(onClick = onUse) else Modifier)
			.padding(14.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(14.dp),
	) {
		Box(
			Modifier.size(10.dp).background(
				if (model.isDownloaded) LumenColors.StatusReady else LumenColors.Outline,
				CircleShape,
			),
		)
		Column(Modifier.weight(1f)) {
			Text(model.name, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
			val sizeText = if (model.sizeBytes > 0) " \u00B7 %.1f GB".format(model.sizeBytes / 1_000_000_000.0) else ""
			val statusText = if (model.isDownloaded) "Ready" else "Not downloaded"
			Text("$statusText$sizeText", style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)

			if (pullProgress is PullProgress.Downloading) {
				Spacer(Modifier.height(4.dp))
				LinearProgressIndicator(
					progress = { pullProgress.completed.toFloat() / pullProgress.total.coerceAtLeast(1) },
					modifier = Modifier.fillMaxWidth().height(4.dp),
					color = LumenColors.Primary,
					trackColor = LumenColors.SurfaceContainerHigh,
				)
			}
			if (pullProgress is PullProgress.Verifying) {
				Spacer(Modifier.height(4.dp))
				Text("Verifying\u2026", style = MaterialTheme.typography.bodySmall, color = LumenColors.Primary)
			}
		}
		if (model.isDownloaded) {
			Button(
				onClick = onUse,
				colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
				shape = RoundedCornerShape(6.dp),
				contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
			) {
				Text("Use", style = MaterialTheme.typography.bodySmall, color = Color.White)
			}
		} else if (pullProgress == null || pullProgress is PullProgress.Error) {
			OutlinedButton(
				onClick = onPull,
				shape = RoundedCornerShape(6.dp),
				contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp),
			) {
				Text("Pull", style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)
			}
		}
	}
}
