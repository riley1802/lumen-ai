package com.lumen.desktop.ui.agentskills

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.lumen.desktop.ui.common.LumenTopBar
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun AgentSkillsScreen(modelName: String, onBack: () -> Unit) {
	Column(Modifier.fillMaxSize().background(LumenColors.Background)) {
		LumenTopBar(title = "Agent Skills — $modelName", showBack = true, onBack = onBack)
		Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
			Text("Agent Skills placeholder", color = LumenColors.OnBackground)
		}
	}
}
