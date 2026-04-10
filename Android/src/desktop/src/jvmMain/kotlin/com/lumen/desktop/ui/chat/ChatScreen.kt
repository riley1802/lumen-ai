package com.lumen.desktop.ui.chat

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
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import java.util.UUID

private enum class MessageSender { USER, ASSISTANT }

private data class UiChatMessage(
	val id: String = UUID.randomUUID().toString(),
	val sender: MessageSender,
	val content: String,
	val isLoading: Boolean = false,
)

@Composable
fun ChatScreen(modelName: String, onBack: () -> Unit) {
	val engine: InferenceEngine = koinInject()
	val coroutineScope = rememberCoroutineScope()
	val listState = rememberLazyListState()

	var messages by remember { mutableStateOf(listOf<UiChatMessage>()) }
	var inputText by remember { mutableStateOf("") }
	var isGenerating by remember { mutableStateOf(false) }
	var thinkingEnabled by remember { mutableStateOf(false) }

	fun sendMessage() {
		val text = inputText.trim()
		if (text.isBlank() || isGenerating) return
		val userMsg = UiChatMessage(sender = MessageSender.USER, content = text)
		messages = messages + userMsg
		inputText = ""
		isGenerating = true

		coroutineScope.launch {
			val loadingMsg = UiChatMessage(sender = MessageSender.ASSISTANT, content = "", isLoading = true)
			messages = messages + loadingMsg

			try {
				val convMessages = messages
					.filter { !it.isLoading }
					.map { msg ->
						ConversationMessage(
							role = when (msg.sender) {
								MessageSender.USER -> MessageRole.USER
								MessageSender.ASSISTANT -> MessageRole.ASSISTANT
							},
							content = msg.content,
						)
					}
				val config = InferenceConfig(
					modelName = modelName,
					thinkingEnabled = thinkingEnabled,
				)
				engine.chat(convMessages, config).collect { token ->
					val last = messages.last()
					messages = messages.dropLast(1) + last.copy(
						content = last.content + token,
						isLoading = false,
					)
				}
			} catch (e: Exception) {
				val last = messages.last()
				messages = messages.dropLast(1) + last.copy(
					content = "Error: ${e.message}",
					isLoading = false,
				)
			} finally {
				isGenerating = false
			}
		}
	}

	LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
		if (messages.isNotEmpty()) {
			listState.animateScrollToItem(messages.size - 1)
		}
	}

	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "AI Chat \u2014 $modelName", showBack = true, onBack = onBack) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text("Thinking", style = MaterialTheme.typography.bodySmall, color = LumenColors.Outline)
				Spacer(Modifier.width(4.dp))
				Switch(
					checked = thinkingEnabled,
					onCheckedChange = { thinkingEnabled = it },
					colors = SwitchDefaults.colors(checkedTrackColor = LumenColors.PrimaryDark),
				)
			}
		}

		LazyColumn(
			state = listState,
			modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
			contentPadding = PaddingValues(vertical = 8.dp),
		) {
			items(messages, key = { it.id }) { msg ->
				MessageBubble(msg)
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
				modifier = Modifier
					.weight(1f)
					.onPreviewKeyEvent { event ->
						if (event.key == Key.Enter && event.type == KeyEventType.KeyDown && !event.isShiftPressed) {
							sendMessage()
							true
						} else false
					},
				placeholder = { Text("Type a message\u2026") },
				enabled = !isGenerating,
				colors = OutlinedTextFieldDefaults.colors(
					focusedBorderColor = LumenColors.Primary,
					unfocusedBorderColor = LumenColors.Outline,
					cursorColor = LumenColors.Primary,
					focusedTextColor = LumenColors.OnBackground,
					unfocusedTextColor = LumenColors.OnBackground,
				),
				shape = RoundedCornerShape(24.dp),
				maxLines = 5,
			)
			IconButton(
				onClick = ::sendMessage,
				enabled = inputText.isNotBlank() && !isGenerating,
			) {
				Icon(
					Icons.AutoMirrored.Filled.Send,
					contentDescription = "Send",
					tint = if (inputText.isNotBlank() && !isGenerating) LumenColors.Primary else LumenColors.Outline,
				)
			}
		}
	}
}

@Composable
private fun MessageBubble(msg: UiChatMessage) {
	val isUser = msg.sender == MessageSender.USER
	Row(
		modifier = Modifier.fillMaxWidth(),
		horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
	) {
		Box(
			modifier = Modifier
				.widthIn(max = 600.dp)
				.background(
					if (isUser) LumenColors.UserBubble else LumenColors.AssistantBubble,
					RoundedCornerShape(
						topStart = 18.dp,
						topEnd = 18.dp,
						bottomStart = if (isUser) 18.dp else 4.dp,
						bottomEnd = if (isUser) 4.dp else 18.dp,
					),
				)
				.padding(horizontal = 16.dp, vertical = 10.dp),
		) {
			if (msg.isLoading) {
				CircularProgressIndicator(
					modifier = Modifier.size(16.dp),
					color = LumenColors.Primary,
					strokeWidth = 2.dp,
				)
			} else {
				SelectionContainer {
					Text(
						msg.content,
						color = if (isUser) LumenColors.UserBubbleText else LumenColors.AssistantBubbleText,
						style = MaterialTheme.typography.bodyMedium,
					)
				}
			}
		}
	}
}
