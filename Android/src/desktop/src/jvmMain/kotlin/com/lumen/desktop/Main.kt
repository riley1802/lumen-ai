package com.lumen.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lumen.desktop.ui.navigation.LumenApp
import com.lumen.desktop.ui.theme.LumenTheme
import com.lumen.shared.di.desktopModule
import com.lumen.shared.di.sharedModule
import org.koin.core.context.startKoin

fun main() = application {
	startKoin {
		modules(sharedModule, desktopModule)
	}

	Window(
		onCloseRequest = ::exitApplication,
		title = "Lumen",
		state = rememberWindowState(width = 1280.dp, height = 800.dp),
	) {
		LumenTheme {
			LumenApp()
		}
	}
}
