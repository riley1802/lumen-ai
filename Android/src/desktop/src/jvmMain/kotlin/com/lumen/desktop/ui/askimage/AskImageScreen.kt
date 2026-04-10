package com.lumen.desktop.ui.askimage

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
fun AskImageScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var selectedFile by remember { mutableStateOf<File?>(null) }
	var imageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
	var imageBytes by remember { mutableStateOf<ByteArray?>(null) }
	var prompt by remember { mutableStateOf("Describe this image in detail.") }
	var response by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Ask Image \u2014 $modelName", showBack = true, onBack = onBack)

		Row(Modifier.weight(1f)) {
			Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState())) {
				Button(
					onClick = {
						coroutineScope.launch {
							val file = withContext(Dispatchers.IO) { pickImageFile() }
							if (file != null) {
								selectedFile = file
								imageBytes = file.readBytes()
								imageBitmap = org.jetbrains.skia.Image.makeFromEncoded(imageBytes!!).toComposeImageBitmap()
							}
						}
					},
					colors = ButtonDefaults.buttonColors(containerColor = LumenColors.SurfaceContainerHigh),
				) {
					Icon(Icons.Default.Add, contentDescription = null, tint = LumenColors.OnBackground)
					Spacer(Modifier.width(8.dp))
					Text("Select Image", color = LumenColors.OnBackground)
				}

				Spacer(Modifier.height(12.dp))

				if (imageBitmap != null) {
					Image(
						bitmap = imageBitmap!!,
						contentDescription = "Selected image",
						modifier = Modifier
							.fillMaxWidth()
							.heightIn(max = 400.dp)
							.background(LumenColors.SurfaceContainer, RoundedCornerShape(12.dp)),
						contentScale = ContentScale.Fit,
					)
					Spacer(Modifier.height(8.dp))
					Text(
						selectedFile?.name ?: "",
						style = MaterialTheme.typography.bodySmall,
						color = LumenColors.Outline,
					)
				}

				Spacer(Modifier.height(12.dp))

				OutlinedTextField(
					value = prompt,
					onValueChange = { prompt = it },
					modifier = Modifier.fillMaxWidth(),
					label = { Text("Prompt") },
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
						val bytes = imageBytes ?: return@Button
						isGenerating = true
						response = ""
						coroutineScope.launch {
							try {
								engine.generateWithImage(prompt, bytes, InferenceConfig(modelName)).collect { token ->
									response += token
								}
							} catch (e: Exception) {
								response = "Error: ${e.message}"
							} finally {
								isGenerating = false
							}
						}
					},
					enabled = imageBytes != null && prompt.isNotBlank() && !isGenerating,
					colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
				) {
					Text(if (isGenerating) "Analyzing\u2026" else "Analyze")
				}
			}

			VerticalDivider(color = LumenColors.SurfaceContainerHigh)

			Column(Modifier.weight(1f).padding(16.dp)) {
				Text("Analysis", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Spacer(Modifier.height(8.dp))
				SelectionContainer {
					Text(
						response.ifEmpty { "Select an image and click Analyze\u2026" },
						color = if (response.isEmpty()) LumenColors.Outline else LumenColors.OnBackground,
						style = MaterialTheme.typography.bodyMedium,
						modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
					)
				}
			}
		}
	}
}

private fun pickImageFile(): File? {
	val chooser = JFileChooser().apply {
		dialogTitle = "Select an image"
		fileFilter = FileNameExtensionFilter("Images", "jpg", "jpeg", "png", "gif", "bmp", "webp")
	}
	return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}
