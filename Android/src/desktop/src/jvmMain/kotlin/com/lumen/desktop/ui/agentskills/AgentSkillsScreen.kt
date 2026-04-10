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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.shared.data.ConversationMessage
import com.lumen.shared.data.InferenceConfig
import com.lumen.shared.data.MessageRole
import com.lumen.shared.engine.InferenceEngine
import com.lumen.shared.tools.ToolRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.util.UUID

private val toolRegistry = ToolRegistry()
private val AGENT_SYSTEM_PROMPT = toolRegistry.generateSystemPrompt()
private val TOOL_REGEX = Regex("""\u0060\u0060\u0060tool\s*\n(\{.*?\})\s*\n\u0060\u0060\u0060""", RegexOption.DOT_MATCHES_ALL)

private enum class AgentMsgType { USER, ASSISTANT, TOOL_CALL, TOOL_RESULT }

private data class AgentMessage(
	val id: String = UUID.randomUUID().toString(),
	val type: AgentMsgType,
	val content: String,
	val isLoading: Boolean = false,
	val toolName: String? = null,
)

private val TOOL_COLORS = mapOf(
	"wikipedia" to LumenColors.IconBlueStart,
	"web_search" to LumenColors.IconGreenStart,
	"calculator" to LumenColors.IconYellowStart,
	"read_file" to LumenColors.IconRedStart,
)

@Composable
fun AgentSkillsScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<AgentMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }

	fun buildConversation(msgs: List<AgentMessage>): MutableList<ConversationMessage> {
		val convMessages = mutableListOf(ConversationMessage.system(AGENT_SYSTEM_PROMPT))
		msgs.filter { !it.isLoading }.forEach { msg ->
			val role = when (msg.type) {
				AgentMsgType.USER -> MessageRole.USER
				AgentMsgType.ASSISTANT, AgentMsgType.TOOL_CALL -> MessageRole.ASSISTANT
				AgentMsgType.TOOL_RESULT -> MessageRole.USER
			}
			convMessages.add(ConversationMessage(role = role, content = msg.content))
		}
		return convMessages
	}

	suspend fun streamResponse(
		engine: InferenceEngine,
		conversation: List<ConversationMessage>,
		config: InferenceConfig,
		currentMessages: List<AgentMessage>,
	): Pair<List<AgentMessage>, String> {
		val loadingMsg = AgentMessage(type = AgentMsgType.ASSISTANT, content = "", isLoading = true)
		messages = currentMessages + loadingMsg

		var fullResponse = ""
		engine.chat(conversation, config).collect { token ->
			fullResponse += token
			val last = messages.last()
			messages = messages.dropLast(1) + last.copy(content = fullResponse, isLoading = false)
		}
		return messages to fullResponse
	}

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		messages = messages + AgentMessage(type = AgentMsgType.USER, content = text)
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			try {
				var currentMessages = messages
				val config = InferenceConfig(modelName)

				// Initial LLM call
				val conversation = buildConversation(currentMessages)
				val (updatedMessages, response) = streamResponse(engine, conversation, config, currentMessages)
				currentMessages = updatedMessages

				// Tool call loop — keep going while the LLM requests tools
				var lastResponse = response
				while (true) {
					val toolCallMatch = TOOL_REGEX.find(lastResponse) ?: break
					val toolJson = toolCallMatch.groupValues[1]

					val toolName = Regex("\"tool\"\\s*:\\s*\"([^\"]+)\"").find(toolJson)?.groupValues?.get(1)
					val tool = toolName?.let { toolRegistry.getTool(it) }

					currentMessages = currentMessages + AgentMessage(
						type = AgentMsgType.TOOL_CALL,
						content = toolJson,
						toolName = toolName,
					)

					val result = if (tool != null) {
						val params = parseToolParams(toolJson)
						withContext(Dispatchers.IO) { tool.execute(params) }
					} else {
						com.lumen.shared.tools.ToolResult("Unknown tool: $toolName", isError = true)
					}

					currentMessages = currentMessages + AgentMessage(
						type = AgentMsgType.TOOL_RESULT,
						content = "Tool result:\n${result.content}",
						toolName = toolName,
					)

					// Follow-up LLM call with updated conversation
					val followUp = buildConversation(currentMessages)
					val (nextMessages, nextResponse) = streamResponse(engine, followUp, config, currentMessages)
					currentMessages = nextMessages
					lastResponse = nextResponse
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
	val accentColor = msg.toolName?.let { TOOL_COLORS[it] } ?: LumenColors.Primary
	val textColor = when (msg.type) {
		AgentMsgType.USER -> LumenColors.UserBubbleText
		AgentMsgType.TOOL_CALL, AgentMsgType.TOOL_RESULT -> accentColor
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
				Column {
					if (isTool && msg.toolName != null) {
						val tool = toolRegistry.getTool(msg.toolName)
						if (tool != null) {
							Row(
								verticalAlignment = Alignment.CenterVertically,
								horizontalArrangement = Arrangement.spacedBy(6.dp),
							) {
								Text(tool.iconEmoji, fontSize = 14.sp)
								Text(
									tool.name,
									style = MaterialTheme.typography.labelMedium,
									color = accentColor,
								)
								if (msg.type == AgentMsgType.TOOL_RESULT) {
									Text(
										"\u2014 result",
										style = MaterialTheme.typography.labelSmall,
										color = LumenColors.Outline,
									)
								}
							}
							Spacer(Modifier.height(4.dp))
						}
					}
					SelectionContainer {
						Text(msg.content, color = textColor, style = MaterialTheme.typography.bodyMedium)
					}
				}
			}
		}
	}
}

private fun parseToolParams(json: String): Map<String, String> {
	return Regex("\"(\\w+)\"\\s*:\\s*\"([^\"]+)\"").findAll(json)
		.associate { it.groupValues[1] to it.groupValues[2] }
		.filterKeys { it != "tool" }
}
