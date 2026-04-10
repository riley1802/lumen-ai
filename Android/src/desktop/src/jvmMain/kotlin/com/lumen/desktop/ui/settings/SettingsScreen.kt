package com.lumen.desktop.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.AppSettings
import com.lumen.shared.data.AppTheme
import com.lumen.shared.repository.ModelInfo
import com.lumen.shared.repository.ModelRepository
import com.lumen.shared.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.net.URI

private sealed class ConnectionTestResult {
	data object Testing : ConnectionTestResult()
	data class Success(val modelCount: Int) : ConnectionTestResult()
	data class Error(val message: String) : ConnectionTestResult()
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
	val settingsRepo: SettingsRepository = koinInject()
	val modelRepo: ModelRepository = koinInject()
	val coroutineScope = rememberCoroutineScope()

	val settings by settingsRepo.settings.collectAsState(initial = AppSettings())
	var models by remember { mutableStateOf(emptyList<ModelInfo>()) }
	var connectionResult by remember { mutableStateOf<ConnectionTestResult?>(null) }
	var urlInput by remember { mutableStateOf("") }
	var urlInitialized by remember { mutableStateOf(false) }

	// Sync URL input with settings on first load
	LaunchedEffect(settings.ollamaBaseUrl) {
		if (!urlInitialized) {
			urlInput = settings.ollamaBaseUrl
			urlInitialized = true
		}
	}

	// Load models for the dropdown
	LaunchedEffect(Unit) {
		try {
			models = modelRepo.listModels()
		} catch (_: Exception) { }
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Settings", showBack = true, onBack = onBack)

		Column(
			Modifier
				.fillMaxSize()
				.verticalScroll(rememberScrollState())
				.padding(horizontal = 24.dp, vertical = 16.dp),
			verticalArrangement = Arrangement.spacedBy(20.dp),
		) {
			// --- General Section ---
			SectionLabel("General")
			Column(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainer, RoundedCornerShape(16.dp))
					.padding(20.dp),
				verticalArrangement = Arrangement.spacedBy(20.dp),
			) {
				// Theme picker
				Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text("Theme", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						AppTheme.entries.forEach { theme ->
							val isSelected = settings.theme == theme
							Box(
								modifier = Modifier
									.height(40.dp)
									.background(
										if (isSelected) LumenColors.TabActive else LumenColors.SurfaceContainerHigh,
										RoundedCornerShape(20.dp),
									)
									.clickable {
										coroutineScope.launch {
											settingsRepo.updateSettings(settings.copy(theme = theme))
										}
									}
									.padding(horizontal = 16.dp),
								contentAlignment = Alignment.Center,
							) {
								Text(
									theme.name.lowercase().replaceFirstChar { it.uppercase() },
									style = MaterialTheme.typography.labelLarge,
									color = if (isSelected) Color.White else LumenColors.Outline,
								)
							}
						}
					}
				}

				// Default model dropdown
				Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Text("Default Model", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
					if (models.isEmpty()) {
						Text(
							"No models available \u2014 pull a model first from Model Manager",
							style = MaterialTheme.typography.bodySmall,
							color = LumenColors.Outline,
						)
					} else {
						var expanded by remember { mutableStateOf(false) }
						Box {
							OutlinedTextField(
								value = settings.defaultModelName.ifBlank { "Select a model\u2026" },
								onValueChange = {},
								readOnly = true,
								modifier = Modifier.fillMaxWidth().clickable { expanded = true },
								colors = OutlinedTextFieldDefaults.colors(
									focusedBorderColor = LumenColors.Primary,
									unfocusedBorderColor = LumenColors.Outline,
									focusedTextColor = LumenColors.OnBackground,
									unfocusedTextColor = LumenColors.OnBackground,
								),
								shape = RoundedCornerShape(12.dp),
								singleLine = true,
							)
							DropdownMenu(
								expanded = expanded,
								onDismissRequest = { expanded = false },
								modifier = Modifier.background(LumenColors.SurfaceContainerHigh),
							) {
								models.forEach { model ->
									DropdownMenuItem(
										text = { Text(model.name, color = LumenColors.OnBackground) },
										onClick = {
											coroutineScope.launch {
												settingsRepo.updateSettings(settings.copy(defaultModelName = model.name))
											}
											expanded = false
										},
									)
								}
							}
						}
					}
				}
			}

			// --- Connection Section ---
			SectionLabel("Connection")
			Column(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainer, RoundedCornerShape(16.dp))
					.padding(20.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Text("Ollama Base URL", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				OutlinedTextField(
					value = urlInput,
					onValueChange = { urlInput = it },
					modifier = Modifier.fillMaxWidth(),
					placeholder = { Text("http://localhost:11434") },
					colors = OutlinedTextFieldDefaults.colors(
						focusedBorderColor = LumenColors.Primary,
						unfocusedBorderColor = LumenColors.Outline,
						cursorColor = LumenColors.Primary,
						focusedTextColor = LumenColors.OnBackground,
						unfocusedTextColor = LumenColors.OnBackground,
					),
					shape = RoundedCornerShape(12.dp),
					singleLine = true,
				)

				Row(
					horizontalArrangement = Arrangement.spacedBy(12.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Button(
						onClick = {
							val url = urlInput.trimEnd('/')
							coroutineScope.launch {
								settingsRepo.updateSettings(settings.copy(ollamaBaseUrl = url))
								connectionResult = ConnectionTestResult.Testing
								connectionResult = testConnection(url)
							}
						},
						colors = ButtonDefaults.buttonColors(
							containerColor = LumenColors.PrimaryDark,
							contentColor = Color.White,
						),
						shape = RoundedCornerShape(12.dp),
					) {
						Text("Save & Test Connection")
					}

					when (val result = connectionResult) {
						is ConnectionTestResult.Testing -> {
							CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
						}
						is ConnectionTestResult.Success -> {
							Box(Modifier.size(8.dp).background(LumenColors.StatusReady, CircleShape))
							Spacer(Modifier.width(4.dp))
							Text(
								"Connected (${result.modelCount} models)",
								style = MaterialTheme.typography.bodySmall,
								color = LumenColors.StatusReady,
							)
						}
						is ConnectionTestResult.Error -> {
							Box(Modifier.size(8.dp).background(LumenColors.IconRedStart, CircleShape))
							Spacer(Modifier.width(4.dp))
							Text(
								result.message,
								style = MaterialTheme.typography.bodySmall,
								color = LumenColors.IconRedStart,
							)
						}
						null -> {}
					}
				}
			}

			// --- About Section ---
			SectionLabel("About")
			Column(
				Modifier
					.fillMaxWidth()
					.background(LumenColors.SurfaceContainer, RoundedCornerShape(16.dp))
					.padding(20.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Text("Lumen", style = MaterialTheme.typography.titleMedium, color = LumenColors.OnBackground)
				Text("Version 1.0.0", style = MaterialTheme.typography.bodyMedium, color = LumenColors.Outline)
				Text(
					"On-device AI, everywhere it matters. Private, fast, and powered by Ollama.",
					style = MaterialTheme.typography.bodySmall,
					color = LumenColors.OnSurfaceVariant,
				)
			}

			Spacer(Modifier.height(24.dp))
		}
	}
}

@Composable
private fun SectionLabel(text: String) {
	Text(
		text,
		style = MaterialTheme.typography.titleSmall,
		color = LumenColors.Outline,
	)
}

private suspend fun testConnection(baseUrl: String): ConnectionTestResult {
	return withContext(Dispatchers.IO) {
		try {
			val body = URI("$baseUrl/api/tags").toURL().readText()
			val modelCount = Regex("\"name\"\\s*:").findAll(body).count()
			ConnectionTestResult.Success(modelCount)
		} catch (e: Exception) {
			ConnectionTestResult.Error(e.message ?: "Connection failed")
		}
	}
}
