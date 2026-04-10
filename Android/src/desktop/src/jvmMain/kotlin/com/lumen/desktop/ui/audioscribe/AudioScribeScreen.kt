package com.lumen.desktop.ui.audioscribe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.ByteArrayOutputStream
import javax.sound.sampled.*

@Composable
fun AudioScribeScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()

	var isRecording by remember { mutableStateOf(false) }
	var audioBytes by remember { mutableStateOf<ByteArray?>(null) }
	var transcription by remember { mutableStateOf("") }
	var isTranscribing by remember { mutableStateOf(false) }
	var recordingSeconds by remember { mutableStateOf(0) }
	val recorder = remember { AudioRecorder() }

	LaunchedEffect(isRecording) {
		if (isRecording) {
			recordingSeconds = 0
			while (isRecording) {
				kotlinx.coroutines.delay(1000)
				recordingSeconds++
			}
		}
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Audio Scribe \u2014 $modelName", showBack = true, onBack = onBack)

		Column(
			Modifier.fillMaxSize().padding(24.dp),
			horizontalAlignment = Alignment.CenterHorizontally,
			verticalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Spacer(Modifier.height(32.dp))

			if (isRecording) {
				Text(
					"\u26AB Recording\u2026 ${recordingSeconds}s",
					style = MaterialTheme.typography.titleMedium,
					color = LumenColors.IconRedStart,
				)
			} else if (audioBytes != null) {
				Text(
					"Recording complete (${recordingSeconds}s)",
					style = MaterialTheme.typography.titleMedium,
					color = LumenColors.StatusReady,
				)
			} else {
				Text(
					"Press Record to start",
					style = MaterialTheme.typography.titleMedium,
					color = LumenColors.OnSurfaceVariant,
				)
			}

			Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
				if (!isRecording) {
					Button(
						onClick = {
							isRecording = true
							audioBytes = null
							transcription = ""
							coroutineScope.launch(Dispatchers.IO) { recorder.startRecording() }
						},
						colors = ButtonDefaults.buttonColors(containerColor = LumenColors.IconRedStart),
					) {
						Text("Record")
					}
				} else {
					Button(
						onClick = {
							isRecording = false
							coroutineScope.launch(Dispatchers.IO) {
								val bytes = recorder.stopRecording()
								withContext(Dispatchers.Main) { audioBytes = bytes }
							}
						},
						colors = ButtonDefaults.buttonColors(containerColor = LumenColors.SurfaceContainerHigh),
					) {
						Text("Stop", color = LumenColors.OnBackground)
					}
				}

				if (audioBytes != null && !isTranscribing) {
					Button(
						onClick = {
							isTranscribing = true
							coroutineScope.launch {
								try {
									transcription = engine.transcribe(audioBytes!!)
									if (transcription.isEmpty()) {
										transcription = "(Transcription returned empty \u2014 this model may not support audio transcription. Try a whisper model.)"
									}
								} catch (e: Exception) {
									transcription = "Error: ${e.message}"
								} finally {
									isTranscribing = false
								}
							}
						},
						colors = ButtonDefaults.buttonColors(containerColor = LumenColors.PrimaryDark),
					) {
						Text("Transcribe")
					}
				}
			}

			if (isTranscribing) {
				CircularProgressIndicator(color = LumenColors.Primary)
			}

			if (transcription.isNotEmpty()) {
				Spacer(Modifier.height(8.dp))
				Text("Transcription", style = MaterialTheme.typography.titleSmall, color = LumenColors.OnBackground)
				Spacer(Modifier.height(4.dp))
				SelectionContainer {
					Text(
						transcription,
						style = MaterialTheme.typography.bodyMedium,
						color = LumenColors.OnBackground,
						modifier = Modifier
							.fillMaxWidth()
							.background(LumenColors.SurfaceContainer, MaterialTheme.shapes.medium)
							.padding(16.dp)
							.verticalScroll(rememberScrollState()),
					)
				}
			}
		}
	}
}

private class AudioRecorder {
	private var targetLine: TargetDataLine? = null
	private val buffer = ByteArrayOutputStream()
	private val audioFormat = AudioFormat(16000f, 16, 1, true, false)

	fun startRecording() {
		buffer.reset()
		val info = DataLine.Info(TargetDataLine::class.java, audioFormat)
		targetLine = (AudioSystem.getLine(info) as TargetDataLine).apply {
			open(audioFormat)
			start()
		}
		val data = ByteArray(1024)
		while (targetLine?.isOpen == true) {
			val bytesRead = targetLine!!.read(data, 0, data.size)
			if (bytesRead > 0) buffer.write(data, 0, bytesRead)
		}
	}

	fun stopRecording(): ByteArray {
		targetLine?.stop()
		targetLine?.close()
		targetLine = null
		return buffer.toByteArray()
	}
}
