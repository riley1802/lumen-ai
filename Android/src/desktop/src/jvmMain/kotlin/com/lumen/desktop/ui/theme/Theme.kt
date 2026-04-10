package com.lumen.desktop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LumenDarkScheme = darkColorScheme(
	primary = LumenColors.Primary,
	onPrimary = LumenColors.OnPrimary,
	background = LumenColors.Background,
	onBackground = LumenColors.OnBackground,
	surface = LumenColors.Surface,
	onSurface = LumenColors.OnSurface,
	surfaceContainer = LumenColors.SurfaceContainer,
	surfaceContainerHigh = LumenColors.SurfaceContainerHigh,
	surfaceContainerHighest = LumenColors.SurfaceContainerHighest,
	onSurfaceVariant = LumenColors.OnSurfaceVariant,
	outline = LumenColors.Outline,
)

@Composable
fun LumenTheme(content: @Composable () -> Unit) {
	MaterialTheme(
		colorScheme = LumenDarkScheme,
		typography = LumenTypography,
		content = content,
	)
}
