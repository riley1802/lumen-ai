package com.lumen.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun HomeScreen(onTaskClick: (String) -> Unit, onModelManagerClick: () -> Unit) {
	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Lumen", showMenu = true, onMenuClick = onModelManagerClick)
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Text("Home — placeholder", color = LumenColors.OnBackground)
		}
	}
}
