package com.lumen.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.navigation.TaskIconGradient
import com.lumen.desktop.ui.theme.LumenColors

@Composable
fun TaskIcon(
	emoji: String,
	gradient: TaskIconGradient,
	modifier: Modifier = Modifier,
	size: Int = 40,
) {
	val brush = when (gradient) {
		TaskIconGradient.RED -> Brush.linearGradient(listOf(LumenColors.IconRedStart, LumenColors.IconRedEnd))
		TaskIconGradient.GREEN -> Brush.linearGradient(listOf(LumenColors.IconGreenStart, LumenColors.IconGreenEnd))
		TaskIconGradient.BLUE -> Brush.linearGradient(listOf(LumenColors.IconBlueStart, LumenColors.IconBlueEnd))
		TaskIconGradient.YELLOW -> Brush.linearGradient(listOf(LumenColors.IconYellowStart, LumenColors.IconYellowEnd))
	}

	Box(
		modifier = modifier
			.size(size.dp)
			.background(brush, RoundedCornerShape(10.dp)),
		contentAlignment = Alignment.Center,
	) {
		Text(emoji, fontSize = (size * 0.45).sp)
	}
}
