package com.lumen.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.desktop.ui.theme.LumenColors
import com.lumen.desktop.ui.theme.NunitoFamily

@Composable
fun LumenTopBar(
	title: String = "Lumen",
	showBack: Boolean = false,
	showMenu: Boolean = false,
	onBack: () -> Unit = {},
	onMenuClick: () -> Unit = {},
	modifier: Modifier = Modifier,
	trailing: @Composable RowScope.() -> Unit = {},
) {
	Row(
		modifier = modifier
			.fillMaxWidth()
			.height(56.dp)
			.padding(horizontal = 24.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		if (showBack) {
			IconButton(onClick = onBack) {
				Icon(
					Icons.AutoMirrored.Filled.ArrowBack,
					contentDescription = "Back",
					tint = LumenColors.OnBackground,
				)
			}
			Spacer(Modifier.width(8.dp))
		}
		if (showMenu) {
			MenuIcon(onClick = onMenuClick)
			Spacer(Modifier.width(16.dp))
		}
		if (title == "Lumen") {
			Text(
				text = "Lumen",
				style = TextStyle(
					fontFamily = NunitoFamily,
					fontWeight = FontWeight.Bold,
					fontSize = 22.sp,
					brush = Brush.horizontalGradient(
						listOf(LumenColors.WordmarkStart, LumenColors.WordmarkEnd),
					),
				),
			)
		} else {
			Text(
				text = title,
				style = TextStyle(
					fontFamily = NunitoFamily,
					fontWeight = FontWeight.SemiBold,
					fontSize = 22.sp,
					color = LumenColors.OnBackground,
				),
				maxLines = 1,
			)
		}
		Spacer(Modifier.weight(1f))
		trailing()
	}
}

@Composable
private fun MenuIcon(onClick: () -> Unit) {
	Column(
		modifier = Modifier
			.size(24.dp)
			.clickable(onClick = onClick),
		verticalArrangement = Arrangement.SpaceEvenly,
	) {
		repeat(3) {
			Box(
				Modifier
					.fillMaxWidth()
					.height(2.dp)
					.background(LumenColors.OnBackground, RoundedCornerShape(1.dp)),
			)
		}
	}
}
