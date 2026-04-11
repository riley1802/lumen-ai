package com.google.ai.edge.gallery.phonedata.ui.explorer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun Sparkline(
	values: List<Long>,
	color: Color = MaterialTheme.colorScheme.primary,
	modifier: Modifier = Modifier,
) {
	val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
	Canvas(modifier = modifier.fillMaxWidth().height(48.dp)) {
		if (values.isEmpty()) return@Canvas
		val barWidth = size.width / values.size
		values.forEachIndexed { i, v ->
			val h = (v / max) * size.height
			val x = i * barWidth
			drawRect(
				color = color,
				topLeft = Offset(x + barWidth * 0.1f, size.height - h),
				size = Size(barWidth * 0.8f, h),
			)
		}
	}
}
