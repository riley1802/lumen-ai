package com.lumen.desktop.ui.agentskills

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
import java.net.URLEncoder
import java.util.UUID

private val AGENT_SYSTEM_PROMPT = """
You are an AI assistant with access to tools. When you need to use a tool, output a JSON block like this:
${"```"}tool
{"tool": "wikipedia", "query": "search terms"}
${"```"}

Available tools:
- wikipedia: Search Wikipedia. Returns a summary of the top result.

Always explain what you're doing before and after using a tool.
""".trimIndent()

private enum class AgentMsgType { USER, ASSISTANT, TOOL_CALL, TOOL_RESULT }

private data class AgentMessage(
	val id: String = UUID.randomUUID().toString(),
	val type: AgentMsgType,
	val content: String,
	val isLoading: Boolean = false,
)

@Composable
fun AgentSkillsScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<AgentMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		messages = messages + AgentMessage(type = AgentMsgType.USER, content = text)
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			val loadingMsg = AgentMessage(type = AgentMsgType.ASSISTANT, content = "", isLoading = true)
			messages = messages + loadingMsg

			try {
				val convMessages = mutableListOf(ConversationMessage.system(AGENT_SYSTEM_PROMPT))
				messages.filter { !it.isLoading }.forEach { msg ->
					val role = when (msg.type) {
						AgentMsgType.USER -> MessageRole.USER
						AgentMsgType.ASSISTANT, AgentMsgType.TOOL_CALL -> MessageRole.ASSISTANT
						AgentMsgType.TOOL_RESULT -> MessageRole.USER
					}
					convMessages.add(ConversationMessage(role = role, content = msg.content))
				}

				var fullResponse = ""
				engine.chat(convMessages, InferenceConfig(modelName)).collect { token ->
					fullResponse += token
					val last = messages.last()
					messages = messages.dropLast(1) + last.copy(content = fullResponse, isLoading = false)
				}

				val toolCallMatch = Regex("\u0060\u0060\u0060tool\\s*\\n(\\{.*?\\})\\s*\\n\u0060\u0060\u0060", RegexOption.DOT_MATCHES_ALL)
					.find(fullResponse)
				if (toolCallMatch != null) {
					val toolJson = toolCallMatch.groupValues[1]
					messages = messages + AgentMessage(type = AgentMsgType.TOOL_CALL, content = toolJson)

					val result = withContext(Dispatchers.IO) { executeToolCall(toolJson) }
					messages = messages + AgentMessage(type = AgentMsgType.TOOL_RESULT, content = "Tool result:\n$result")

					val followUp = mutableListOf(ConversationMessage.system(AGENT_SYSTEM_PROMPT))
					messages.filter { !it.isLoading }.forEach { msg ->
						val role = when (msg.type) {
							AgentMsgType.USER -> MessageRole.USER
							AgentMsgType.ASSISTANT, AgentMsgType.TOOL_CALL -> MessageRole.ASSISTANT
							AgentMsgType.TOOL_RESULT -> MessageRole.USER
						}
						followUp.add(ConversationMessage(role = role, content = msg.content))
					}

					val followUpMsg = AgentMessage(type = AgentMsgType.ASSISTANT, content = "", isLoading = true)
					messages = messages + followUpMsg

					var followUpResponse = ""
					engine.chat(followUp, InferenceConfig(modelName)).collect { token ->
						followUpResponse += token
						val last = messages.last()
						messages = messages.dropLast(1) + last.copy(content = followUpResponse, isLoading = false)
					}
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
		LumenTopBar(title = "Agent Skills \u2014 $modelName", showBack = true, onBack = onBack)

		LazyColumn(
			state = listState,
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(messages, key = { it.id }) { msg ->
				AgentMessageBubble(msg)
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
				placeholder = { Text("Ask the agent\u2026") },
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
private fun AgentMessageBubble(msg: AgentMessage) {
	val isUser = msg.type == AgentMsgType.USER
	val isTool = msg.type == AgentMsgType.TOOL_CALL || msg.type == AgentMsgType.TOOL_RESULT
	val bgColor = when (msg.type) {
		AgentMsgType.USER -> LumenColors.UserBubble
		AgentMsgType.ASSISTANT -> LumenColors.AssistantBubble
		AgentMsgType.TOOL_CALL -> LumenColors.SurfaceContainerHigh
		AgentMsgType.TOOL_RESULT -> LumenColors.SurfaceContainerHigh
	}
	val textColor = when (msg.type) {
		AgentMsgType.USER -> LumenColors.UserBubbleText
		AgentMsgType.TOOL_CALL, AgentMsgType.TOOL_RESULT -> LumenColors.Primary
		else -> LumenColors.AssistantBubbleText
	}

	Row(
		modifier = Modifier.fillMaxWidth(),
		horizontalArrangement = when {
			isUser -> Arrangement.End
			isTool -> Arrangement.Center
			else -> Arrangement.Start
		},
	) {
		Box(
			modifier = Modifier
				.widthIn(max = if (isTool) 700.dp else 600.dp)
				.background(bgColor, RoundedCornerShape(if (isTool) 8.dp else 18.dp))
				.padding(horizontal = 16.dp, vertical = 10.dp),
		) {
			if (msg.isLoading) {
				CircularProgressIndicator(Modifier.size(16.dp), LumenColors.Primary, strokeWidth = 2.dp)
			} else {
				SelectionContainer {
					Text(msg.content, color = textColor, style = MaterialTheme.typography.bodyMedium)
				}
			}
		}
	}
}

private fun executeToolCall(json: String): String {
	return try {
		val query = Regex("\"query\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)
			?: return "Error: no query found in tool call"
		val encoded = URLEncoder.encode(query, "UTF-8")
		val url = java.net.URL("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
		val response = url.readText()
		val extract = Regex("\"extract\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(response)?.groupValues?.get(1)
		extract?.replace("\\n", "\n")?.replace("\\\"", "\"") ?: "No summary found for: $query"
	} catch (e: Exception) {
		"Tool error: ${e.message}"
	}
}
