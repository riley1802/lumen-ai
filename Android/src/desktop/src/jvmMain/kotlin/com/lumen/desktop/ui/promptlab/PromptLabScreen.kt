package com.lumen.desktop.ui.promptlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class PromptTemplate(val label: String, val options: List<String>) {
	FREE_FORM("Free Form", emptyList()),
	REWRITE_TONE("Rewrite Tone", listOf("Formal", "Casual", "Friendly", "Polite", "Enthusiastic", "Concise")),
	SUMMARIZE("Summarize", listOf("Key bullet points", "Short paragraph", "Concise summary", "Headline", "One sentence")),
	CODE_SNIPPET("Code Snippet", listOf("C++", "Java", "JavaScript", "Kotlin", "Python", "Swift", "TypeScript"));

	fun buildPrompt(userInput: String, selectedOption: String?): String = when (this) {
		FREE_FORM -> userInput
		REWRITE_TONE -> "Rewrite the following text in a ${selectedOption ?: "formal"} tone:\n\n$userInput"
		SUMMARIZE -> "Summarize the following text as ${selectedOption ?: "key bullet points"}:\n\n$userInput"
		CODE_SNIPPET -> "Convert the following description to a ${selectedOption ?: "Kotlin"} code snippet:\n\n$userInput"
	}
}

@Composable
fun PromptLabScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var selectedTemplate by remember { mutableStateOf(PromptTemplate.FREE_FORM) }
	var selectedOption by remember { mutableStateOf<String?>(null) }
	var temperature by remember { mutableStateOf(1.0f) }
	var topP by remember { mutableStateOf(0.95f) }
	var maxTokens by remember { mutableStateOf(2048) }
	var prompt by remember { mutableStateOf("") }
	var response by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Prompt Lab \u2014 $modelName", showBack = true, onBack = onBack)

		ScrollableTabRow(
			selectedTabIndex = selectedTemplate.ordinal,
			containerColor = LumenColors.Background,
			contentColor = LumenColors.Primary,
			edgePadding = 16.dp,
		) {
			PromptTemplate.entries.forEach { template ->
				Tab(
					selected = selectedTemplate == template,
					onClick = {
						selectedTemplate = template
						selectedOption = template.options.firstOrNull()
					},
					text = { Text(template.label) },
				)
			}
		}

		Row(Modifier.weight(1f)) {
			Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState())) {
				if (selectedTemplate.options.isNotEmpty()) {
					Text("Style", style = MaterialTheme.typography.labelLarge, color = LumenColors.OnSurfaceVariant)
					Spacer(Modifier.height(4.dp))
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						selectedTemplate.options.forEach { opt ->
							FilterChip(
								selected = selectedOption == opt,
								onClick = { selectedOption = opt },
								label = { Text(opt, style = MaterialTheme.typography.bodySmall) },
								colors = FilterChipDefaults.filterChipColors(
									selectedContainerColor = LumenColors.PrimaryDark,
									selectedLabelColor = LumenColors.UserBubbleText,
								),
							)
						}
					}
					Spacer(Modifier.height(12.dp))
				}

				ParameterRow("Temperature", temperature, 0f..2f) { temperature = it }
				ParameterRow("Top P", topP, 0f..1f) { topP = it }
				ParameterRow("Max Tokens", maxTokens.toFloat(), 64f..8192f) { maxTokens = it.toInt() }

				Spacer(Modifier.height(12.dp))

				OutlinedTextField(
					value = prompt,
					onValueChange = { prompt = it },
					modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
					placeholder = { Text("Enter your prompt\u2026") },
					colors = OutlinedTextFieldDefaults.colors(
						focusedBorderColor = LumenColors.Primary,
						unfocusedBorderColor = LumenColors.Outline,
						cursorColor = LumenColors.Primary,
						focusedTextColor = LumenColors.OnBackground,
						unfocusedTextColor = LumenColors.OnBackground,
					),
				)

				Spacer(Modifier.height(12.dp))

				Button(
					onClick = {
						isGenerating = true
						response = ""
						coroutineScope.launch {
							try {
								val config = InferenceConfig(
									modelName = modelName,
									temperature = temperature,
									topP = topP,
									maxTokens = maxTokens,
								)
								val fullPrompt = selectedTemplate.buildPrompt(prompt, selectedOption)
								engine.chat(
									listOf(ConversationMessage.user(fullPrompt)),
									config,
								).collect { token -> response += token }
							} catch (e: Exception) {
								response = "Error: ${e.message}"
							} finally {
								isGenerating = false
							}
						}
					},
					enabled = prompt.isNotBlank() && !isGenerating,
					colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
				) {
					Text(if (isGenerating) "Generating\u2026" else "Generate")
				}
			}

			VerticalDivider(color = LumenColors.SurfaceContainerHigh)

			Column(Modifier.weight(1f).padding(16.dp)) {
				Text("Response", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Spacer(Modifier.height(8.dp))
				SelectionContainer {
					Text(
						text = response.ifEmpty { "Response will appear here\u2026" },
						color = if (response.isEmpty()) LumenColors.Outline else LumenColors.OnBackground,
						style = MaterialTheme.typography.bodyMedium,
						modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
					)
				}
			}
		}
	}
}

@Composable
private fun ParameterRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
	Row(
		verticalAlignment = Alignment.CenterVertically,
		modifier = Modifier.padding(vertical = 2.dp),
	) {
		Text(
			label,
			style = MaterialTheme.typography.bodySmall,
			color = LumenColors.OnSurfaceVariant,
			modifier = Modifier.width(100.dp),
		)
		Slider(
			value = value,
			onValueChange = onValueChange,
			valueRange = range,
			modifier = Modifier.weight(1f),
			colors = SliderDefaults.colors(thumbColor = LumenColors.Primary, activeTrackColor = LumenColors.Primary),
		)
		Text(
			if (range.endInclusive > 100) "${value.toInt()}" else "%.2f".format(value),
			style = MaterialTheme.typography.bodySmall,
			color = LumenColors.Outline,
			modifier = Modifier.width(60.dp),
		)
	}
}
