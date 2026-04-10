package com.lumen.desktop.ui.tinygarden

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private data class Plant(
	val name: String,
	val emoji: String,
	val growthStage: Int = 0,
	val maxStage: Int = 4,
	val lastWatered: Long = System.currentTimeMillis(),
)

private val STAGE_LABELS = listOf("Seed", "Sprout", "Growing", "Blooming", "Mature")

@Composable
fun TinyGardenScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var plants by remember {
		mutableStateOf(
			listOf(
				Plant("Sunflower", "\uD83C\uDF3B"),
				Plant("Rose", "\uD83C\uDF39"),
				Plant("Tulip", "\uD83C\uDF37"),
				Plant("Cactus", "\uD83C\uDF35"),
			),
		)
	}
	var commentary by remember { mutableStateOf("Welcome to your garden! Water your plants to help them grow.") }
	var isThinking by remember { mutableStateOf(false) }

	LaunchedEffect(Unit) {
		while (true) {
			delay(30_000)
			plants = plants.map { plant ->
				val timeSinceWatered = System.currentTimeMillis() - plant.lastWatered
				if (timeSinceWatered < 60_000 && plant.growthStage < plant.maxStage) {
					plant.copy(growthStage = plant.growthStage + 1)
				} else {
					plant
				}
			}
		}
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Tiny Garden \u2014 $modelName", showBack = true, onBack = onBack)

		Column(
			Modifier.fillMaxSize().padding(24.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			Row(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainer, RoundedCornerShape(24.dp))
					.padding(32.dp),
				horizontalArrangement = Arrangement.SpaceEvenly,
			) {
				plants.forEach { plant ->
					PlantCell(plant) {
						plants = plants.map {
							if (it.name == plant.name) it.copy(lastWatered = System.currentTimeMillis()) else it
						}
						isThinking = true
						coroutineScope.launch {
							try {
								val prompt = "I just watered my ${plant.name} (stage: ${STAGE_LABELS[plant.growthStage]}). Give me a short, fun one-sentence gardening tip or comment about this plant. Be playful."
								val response = StringBuilder()
								engine.chat(
									listOf(ConversationMessage.user(prompt)),
									InferenceConfig(modelName, maxTokens = 100),
								).collect { token -> response.append(token) }
								commentary = response.toString()
							} catch (e: Exception) {
								commentary = "Your ${plant.name} looks happy after watering!"
							} finally {
								isThinking = false
							}
						}
					}
				}
			}

			Spacer(Modifier.height(24.dp))

			Box(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainerHigh, RoundedCornerShape(16.dp))
					.padding(16.dp),
			) {
				if (isThinking) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
						Spacer(Modifier.width(8.dp))
						Text("Thinking\u2026", color = LumenColors.Outline, style = MaterialTheme.typography.bodyMedium)
					}
				} else {
					Text(commentary, color = LumenColors.OnBackground, style = MaterialTheme.typography.bodyMedium)
				}
			}
		}
	}
}

@Composable
private fun PlantCell(plant: Plant, onWater: () -> Unit) {
	Column(horizontalAlignment = Alignment.CenterHorizontally) {
		val fontSize = (32 + plant.growthStage * 8).sp
		Text(plant.emoji, fontSize = fontSize)
		Spacer(Modifier.height(4.dp))
		Text(plant.name, style = MaterialTheme.typography.bodySmall, color = LumenColors.OnBackground)
		Text(
			STAGE_LABELS[plant.growthStage],
			style = MaterialTheme.typography.labelMedium,
			color = LumenColors.Outline,
		)
		LinearProgressIndicator(
			progress = { plant.growthStage.toFloat() / plant.maxStage },
			modifier = Modifier.width(60.dp).height(4.dp).padding(top = 4.dp),
			color = LumenColors.StatusReady,
			trackColor = LumenColors.SurfaceContainerHigh,
		)
		Spacer(Modifier.height(8.dp))
		TextButton(onClick = onWater) {
			Text("\uD83D\uDCA7 Water", style = MaterialTheme.typography.bodySmall, color = LumenColors.Primary)
		}
	}
}
