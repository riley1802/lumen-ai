package com.lumen.desktop.ui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import com.lumen.desktop.ui.agentskills.AgentSkillsScreen
import com.lumen.desktop.ui.askimage.AskImageScreen
import com.lumen.desktop.ui.audioscribe.AudioScribeScreen
import com.lumen.desktop.ui.chat.ChatScreen
import com.lumen.desktop.ui.desktopactions.DesktopActionsScreen
import com.lumen.desktop.ui.home.HomeScreen
import com.lumen.desktop.ui.modellist.ModelListScreen
import com.lumen.desktop.ui.modelmanager.ModelManagerScreen
import com.lumen.desktop.ui.phoneexplorer.PhoneExplorerScreen
import com.lumen.desktop.ui.promptlab.PromptLabScreen
import com.lumen.desktop.ui.settings.SettingsScreen
import com.lumen.desktop.ui.tinygarden.TinyGardenScreen

@Composable
fun LumenApp() {
	var currentScreen by remember { mutableStateOf<Screen>(Screen.Home) }
	val backStack = remember { mutableStateListOf<Screen>() }
	val focusRequester = remember { FocusRequester() }

	fun navigateTo(screen: Screen) {
		backStack.add(currentScreen)
		currentScreen = screen
	}

	fun goBack() {
		if (backStack.isNotEmpty()) {
			currentScreen = backStack.removeLast()
		}
	}

	LaunchedEffect(Unit) { focusRequester.requestFocus() }

	Box(
		Modifier
			.fillMaxSize()
			.focusRequester(focusRequester)
			.focusable()
			.onPreviewKeyEvent { event ->
				if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
					goBack()
					true
				} else false
			},
	) {
		Crossfade(targetState = currentScreen) { screen ->
			when (screen) {
				is Screen.Home -> HomeScreen(
					onTaskClick = { taskId ->
						if (taskId == "phone_explorer") {
							navigateTo(Screen.PhoneExplorer)
						} else {
							navigateTo(Screen.ModelList(taskId))
						}
					},
					onModelManagerClick = { navigateTo(Screen.ModelManager) },
					onSettingsClick = { navigateTo(Screen.Settings) },
				)
				is Screen.ModelList -> ModelListScreen(
					taskId = screen.taskId,
					onModelSelected = { model -> navigateTo(Screen.Task(screen.taskId, model)) },
					onBack = ::goBack,
				)
				is Screen.Task -> TaskRouter(
					taskId = screen.taskId,
					modelName = screen.modelName,
					onBack = ::goBack,
				)
				is Screen.ModelManager -> ModelManagerScreen(onBack = ::goBack)
				is Screen.Settings -> SettingsScreen(onBack = ::goBack)
				is Screen.PhoneExplorer -> PhoneExplorerScreen(onBack = ::goBack)
			}
		}
	}
}

@Composable
private fun TaskRouter(taskId: String, modelName: String, onBack: () -> Unit) {
	when (taskId) {
		"chat" -> ChatScreen(modelName, onBack)
		"ask_image" -> AskImageScreen(modelName, onBack)
		"audio_scribe" -> AudioScribeScreen(modelName, onBack)
		"prompt_lab" -> PromptLabScreen(modelName, onBack)
		"agent_skills" -> AgentSkillsScreen(modelName, onBack)
		"desktop_actions" -> DesktopActionsScreen(modelName, onBack)
		"tiny_garden" -> TinyGardenScreen(modelName, onBack)
	}
}
