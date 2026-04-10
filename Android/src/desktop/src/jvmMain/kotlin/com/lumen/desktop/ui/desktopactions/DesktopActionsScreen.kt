package com.lumen.desktop.ui.desktopactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import com.lumen.shared.engine.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.util.UUID

private val ACTIONS_SYSTEM_PROMPT = """
You are a desktop automation assistant. When the user asks you to perform an action, respond with a JSON action block:

${"```"}action
{"action": "shell", "command": "ls -la"}
${"```"}

Available actions:
- shell: Run a shell command. Fields: command (string)
- open_file: Open a file in the default application. Fields: path (string)
- clipboard_read: Read clipboard contents. No extra fields.
- clipboard_write: Write text to clipboard. Fields: content (string)
- list_windows: List open windows. No extra fields.

For destructive operations (delete, overwrite), always warn the user and ask for confirmation first.
If the request is conversational and doesn't need an action, respond normally without an action block.
""".trimIndent()

private enum class ActionMsgType { USER, ASSISTANT, ACTION_OUTPUT }

private data class ActionMessage(
	val id: String = UUID.randomUUID().toString(),
	val type: ActionMsgType,
	val content: String,
	val isLoading: Boolean = false,
)

@Composable
fun DesktopActionsScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<ActionMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		messages = messages + ActionMessage(type = ActionMsgType.USER, content = text)
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			messages = messages + ActionMessage(type = ActionMsgType.ASSISTANT, content = "", isLoading = true)
			try {
				val conv = mutableListOf(ConversationMessage.system(ACTIONS_SYSTEM_PROMPT))
				messages.filter { !it.isLoading }.forEach { msg ->
					val role = when (msg.type) {
						ActionMsgType.USER -> MessageRole.USER
						ActionMsgType.ASSISTANT -> MessageRole.ASSISTANT
						ActionMsgType.ACTION_OUTPUT -> MessageRole.USER
					}
					conv.add(ConversationMessage(role = role, content = msg.content))
				}

				var fullResponse = ""
				engine.chat(conv, InferenceConfig(modelName)).collect { token ->
					fullResponse += token
					val last = messages.last()
					messages = messages.dropLast(1) + last.copy(content = fullResponse, isLoading = false)
				}

				val actionMatch = Regex("```action\\s*\\n(\\{.*?\\})\\s*\\n```", RegexOption.DOT_MATCHES_ALL)
					.find(fullResponse)
				if (actionMatch != null) {
					val actionJson = actionMatch.groupValues[1]
					val result = withContext(Dispatchers.IO) { executeDesktopAction(actionJson) }
					messages = messages + ActionMessage(
						type = ActionMsgType.ACTION_OUTPUT,
						content = "\u2699\uFE0F Action output:\n$result",
					)
				}
			} catch (e: Exception) {
				val last = messages.last()
				messages = messages.dropLast(1) + last.copy(content = "Error: ${e.message}", isLoading = false)
			} finally {
				isGenerating = false
			}
		}
	}

	LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
		if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Desktop Actions \u2014 $modelName", showBack = true, onBack = onBack)

		LazyColumn(
			state = listState,
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(messages, key = { it.id }) { msg ->
				ActionMessageBubble(msg)
			}
		}

		Row(
			Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = inputText,
				onValueChange = { inputText = it },
				modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
					if (event.key == Key.Enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
						sendMessage(); true
					} else false
				},
				placeholder = { Text("What should I do\u2026") },
				enabled = !isGenerating,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
				shape = RoundedCornerShape(24.dp),
			)
			IconButton(onClick = ::sendMessage, enabled = inputText.isNotBlank() && !isGenerating) {
				Icon(Icons.AutoMirrored.Filled.Send, "Send",
					tint = if (inputText.isNotBlank() && !isGenerating) LumenColors.Primary else LumenColors.Outline)
			}
		}
	}
}

@Composable
private fun ActionMessageBubble(msg: ActionMessage) {
	val isUser = msg.type == ActionMsgType.USER
	val isOutput = msg.type == ActionMsgType.ACTION_OUTPUT
	val bgColor = when (msg.type) {
		ActionMsgType.USER -> LumenColors.UserBubble
		ActionMsgType.ASSISTANT -> LumenColors.AssistantBubble
		ActionMsgType.ACTION_OUTPUT -> LumenColors.SurfaceContainerHigh
	}
	Row(
		Modifier.fillMaxWidth(),
		horizontalArrangement = when {
			isUser -> Arrangement.End
			isOutput -> Arrangement.Center
			else -> Arrangement.Start
		},
	) {
		Box(
			Modifier
				.widthIn(max = if (isOutput) 700.dp else 600.dp)
				.background(bgColor, RoundedCornerShape(if (isOutput) 8.dp else 18.dp))
				.padding(horizontal = 16.dp, vertical = 10.dp),
		) {
			if (msg.isLoading) {
				CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
			} else {
				SelectionContainer {
					Text(
						msg.content,
						color = if (isUser) LumenColors.UserBubbleText
						else if (isOutput) LumenColors.Primary
						else LumenColors.AssistantBubbleText,
						style = MaterialTheme.typography.bodyMedium,
					)
				}
			}
		}
	}
}

private fun executeDesktopAction(json: String): String {
	return try {
		val action = Regex("\"action\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)
			?: return "Error: no action field"
		when (action) {
			"shell" -> {
				val command = Regex("\"command\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
					?: return "Error: no command field"
				val process = ProcessBuilder("sh", "-c", command)
					.redirectErrorStream(true)
					.start()
				val output = process.inputStream.bufferedReader().readText()
				val exitCode = process.waitFor()
				"Exit code: $exitCode\n$output"
			}
			"open_file" -> {
				val path = Regex("\"path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
					?: return "Error: no path field"
				val file = File(path)
				if (!file.exists()) return "Error: file not found: $path"
				java.awt.Desktop.getDesktop().open(file)
				"Opened: $path"
			}
			"clipboard_read" -> {
				val clipboard = Toolkit.getDefaultToolkit().systemClipboard
				val data = clipboard.getData(DataFlavor.stringFlavor) as? String
				data ?: "(empty clipboard)"
			}
			"clipboard_write" -> {
				val content = Regex("\"content\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)
					?: return "Error: no content field"
				val clipboard = Toolkit.getDefaultToolkit().systemClipboard
				clipboard.setContents(StringSelection(content), null)
				"Copied to clipboard: ${content.take(100)}"
			}
			"list_windows" -> {
				val process = ProcessBuilder("wmctrl", "-l").redirectErrorStream(true).start()
				process.inputStream.bufferedReader().readText().ifBlank {
					"(wmctrl not installed \u2014 install with: sudo pacman -S wmctrl)"
				}
			}
			else -> "Unknown action: $action"
		}
	} catch (e: Exception) {
		"Action error: ${e.message}"
	}
}
