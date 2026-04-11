package com.lumen.desktop.ui.navigation

sealed class Screen {
	data object Home : Screen()
	data class ModelList(val taskId: String) : Screen()
	data class Task(val taskId: String, val modelName: String) : Screen()
	data object ModelManager : Screen()
	data object Settings : Screen()
	data object PhoneExplorer : Screen()
}
