package com.lumen.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.common.TaskIcon
import com.lumen.desktop.ui.navigation.ALL_TASKS
import com.lumen.desktop.ui.navigation.TaskCategory
import com.lumen.desktop.ui.navigation.TaskDefinition
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun HomeScreen(
	onTaskClick: (String) -> Unit,
	onModelManagerClick: () -> Unit,
	onSettingsClick: () -> Unit = {},
) {
	var selectedCategory by remember { mutableStateOf(TaskCategory.LLM) }
	val filteredTasks = remember(selectedCategory) { ALL_TASKS.filter { it.category == selectedCategory } }
	val featuredTasks = remember(filteredTasks) { filteredTasks.filter { it.isFeatured } }
	val gridTasks = remember(filteredTasks) { filteredTasks.filter { !it.isFeatured } }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Lumen", showMenu = true, onMenuClick = onModelManagerClick) {
			IconButton(onClick = onSettingsClick) {
				Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = LumenColors.OnBackground)
			}
		}

		Column(
			Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(bottom = 48.dp),
		) {
			// Hero header
			Column(Modifier.padding(horizontal = 24.dp).padding(top = 16.dp)) {
				Text(
					buildAnnotatedString {
						append("On-device AI, ")
						withStyle(SpanStyle(brush = Brush.horizontalGradient(
							listOf(LumenColors.WordmarkStart, LumenColors.WordmarkEnd),
						))) {
							append("everywhere it matters.")
						}
					},
					style = MaterialTheme.typography.headlineMedium,
					color = LumenColors.OnBackground,
				)
				Spacer(Modifier.height(8.dp))
				Text(
					"Run the world\u2019s best open-source models fully offline \u2014 private, fast, and on your hardware. Powered by Ollama and LiteRT.",
					style = MaterialTheme.typography.bodyMedium,
					color = LumenColors.OnSurfaceVariant,
				)
				Spacer(Modifier.height(20.dp))
				Row(verticalAlignment = Alignment.CenterVertically) {
					Box(
						Modifier.size(8.dp).background(
							Brush.linearGradient(listOf(LumenColors.Primary, LumenColors.PrimaryDark)),
							CircleShape,
						),
					)
					Spacer(Modifier.width(8.dp))
					Text("Featured", style = MaterialTheme.typography.titleMedium, color = LumenColors.OnBackground)
				}
				Spacer(Modifier.height(4.dp))
				Text(
					"AI Chat and Agent Skills now support Gemma 4 \u2014 try them below.",
					style = MaterialTheme.typography.bodyMedium,
					color = LumenColors.OnSurfaceVariant,
				)
				Spacer(Modifier.height(20.dp))
			}

			// Category tabs
			Row(
				Modifier.padding(horizontal = 16.dp).padding(bottom = 28.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				TaskCategory.entries.forEach { category ->
					CategoryTab(
						label = category.name,
						isActive = category == selectedCategory,
						onClick = { selectedCategory = category },
					)
				}
			}

			// Featured cards
			Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
				featuredTasks.forEach { task ->
					FeaturedCard(task, onClick = { onTaskClick(task.id) })
				}
			}

			// Section label
			Text(
				"Explore use cases",
				style = MaterialTheme.typography.titleMedium,
				color = LumenColors.OnBackground,
				modifier = Modifier.padding(start = 24.dp, top = 22.dp, bottom = 16.dp),
			)

			// 4-column task grid
			val chunked = gridTasks.chunked(4)
			Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
				chunked.forEach { row ->
					Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
						row.forEach { task ->
							TaskCard(task, onClick = { onTaskClick(task.id) }, modifier = Modifier.weight(1f))
						}
						repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
					}
				}
			}
		}
	}
}

@Composable
private fun CategoryTab(label: String, isActive: Boolean, onClick: () -> Unit) {
	Box(
		modifier = Modifier
			.height(40.dp)
			.background(
				if (isActive) LumenColors.TabActive else Color.Transparent,
				RoundedCornerShape(20.dp),
			)
			.clickable(onClick = onClick)
			.padding(horizontal = 16.dp),
		contentAlignment = Alignment.Center,
	) {
		Text(
			label,
			style = MaterialTheme.typography.labelLarge,
			color = if (isActive) Color.White else LumenColors.Outline,
		)
	}
}

@Composable
private fun FeaturedCard(task: TaskDefinition, onClick: () -> Unit) {
	Row(
		modifier = Modifier
			.fillMaxWidth()
			.background(LumenColors.SurfaceContainer, RoundedCornerShape(24.dp))
			.clickable(onClick = onClick)
			.padding(20.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(16.dp),
	) {
		TaskIcon(emoji = task.iconEmoji, gradient = task.iconGradient)
		Column(Modifier.weight(1f)) {
			Text("${task.modelCount} Models", style = MaterialTheme.typography.labelMedium, color = LumenColors.Outline)
			Text(task.title, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
			Text(task.description, style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)
		}
	}
}

@Composable
private fun TaskCard(task: TaskDefinition, onClick: () -> Unit, modifier: Modifier = Modifier) {
	Column(
		modifier = modifier
			.background(LumenColors.SurfaceContainerHigh, RoundedCornerShape(24.dp))
			.clickable(onClick = onClick)
			.padding(20.dp),
		verticalArrangement = Arrangement.spacedBy(16.dp),
	) {
		TaskIcon(emoji = task.iconEmoji, gradient = task.iconGradient)
		Column {
			Text("${task.modelCount} Models", style = MaterialTheme.typography.labelMedium, color = LumenColors.Outline)
			Text(task.title, style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
			Text(task.description, style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline, maxLines = 2)
		}
	}
}
