/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package com.google.ai.edge.gallery.customtasks.gardenlab

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.google.ai.edge.gallery.customtasks.gardenlab.agent.Generation
import com.google.ai.edge.gallery.customtasks.gardenlab.work.IterationScheduler
import com.google.ai.edge.gallery.data.ModelDownloadStatusType
import com.google.ai.edge.gallery.data.Task
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel
import kotlinx.coroutines.flow.collectLatest
import org.koin.androidx.compose.koinViewModel

private const val ASSETS_BASE_URL = "https://appassets.androidplatform.net"

/** The main screen composable for Garden Lab. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GardenLabScreen(
  task: Task,
  modelManagerViewModel: ModelManagerViewModel,
  bottomPadding: Dp,
  viewModel: GardenLabViewModel = koinViewModel(),
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val uiState by viewModel.uiState.collectAsState()
  val context = LocalContext.current
  var webViewRef: WebView? by remember { mutableStateOf(null) }

  // Schedule periodic worker on first screen open (idempotent — WorkManager UPDATE policy).
  LaunchedEffect(uiState.loaded, uiState.intervalMin, uiState.paused) {
    if (uiState.loaded && !uiState.paused) {
      IterationScheduler.schedule(context, uiState.intervalMin)
    }
  }

  // Start / stop the live tick loop when screen is on/off.
  DisposableEffect(Unit) {
    viewModel.startLiveMode()
    onDispose { viewModel.stopLiveMode() }
  }

  // Forward diff JSONs to the WebView.
  LaunchedEffect(Unit) {
    viewModel.diffFlow.collectLatest { diff ->
      webViewRef?.evaluateJavascript("gardenlab.applyDiff($diff)", null)
    }
  }

  // Check the model is downloaded. If not, show a download CTA.
  val model = task.models.firstOrNull { it.name == GARDEN_LAB_MODEL_NAME } ?: task.models.firstOrNull()
  val modelStatus = model?.let { modelManagerUiState.modelDownloadStatus[it.name]?.status }
  val modelReady = modelStatus == ModelDownloadStatusType.SUCCEEDED

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface)
      .padding(bottom = bottomPadding),
  ) {
    TopBar(uiState = uiState)

    if (!modelReady) {
      ModelDownloadPanel(modelName = GARDEN_LAB_MODEL_NAME)
    } else {
      // WebView with the live render.
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1.2f, fill = true),
      ) {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { ctx ->
            val assetLoader = WebViewAssetLoader.Builder()
              .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
              .build()
            WebView(ctx).apply {
              webViewRef = this
              layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
              )
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.mediaPlaybackRequiresUserGesture = false
              webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                  view: WebView?,
                  request: WebResourceRequest,
                ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
              }
              loadUrl("$ASSETS_BASE_URL/assets/gardenlab/index.html")
            }
          },
        )
      }

      InfoPanel(uiState = uiState, modifier = Modifier.weight(1f, fill = true))

      ActionBar(
        uiState = uiState,
        onIterate = viewModel::iterateNow,
        onPauseToggle = { viewModel.setPaused(!uiState.paused) },
        onIntervalChange = viewModel::setIntervalMinutes,
      )

      HintInputRow(onSubmit = viewModel::submitHint)
    }
  }
}

@Composable
private fun TopBar(uiState: GardenLabUiState) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = "Garden Lab",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
    Text(
      text = "Gen ${if (uiState.currentGeneration < 0) 0 else uiState.currentGeneration}  •  $GARDEN_LAB_MODEL_NAME",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun ModelDownloadPanel(modelName: String) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      "Garden Lab needs $modelName",
      style = MaterialTheme.typography.titleMedium,
    )
    Text(
      "This task is locked to a single on-device model so the AI's learning curve is reproducible across runs. Download $modelName from the model picker in another task, then come back here.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun InfoPanel(uiState: GardenLabUiState, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp)
      .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text("Score over generations", style = MaterialTheme.typography.labelLarge)
    ScoreSparkline(uiState.history)

    val latest = uiState.history.firstOrNull()
    if (latest != null) {
      Text("Latest critique", style = MaterialTheme.typography.labelLarge)
      Text(
        latest.critique.ifBlank { "(no critique)" },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Text("Generation history", style = MaterialTheme.typography.labelLarge)
    uiState.history.take(10).forEach { g -> GenerationRow(g) }

    if (uiState.pendingHints.isNotEmpty()) {
      Text("Pending hints", style = MaterialTheme.typography.labelLarge)
      uiState.pendingHints.forEach { h ->
        Text("• $h", style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}

@Composable
private fun GenerationRow(g: Generation) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    val statusLabel = when (g.status) {
      Generation.Status.OK -> "ok"
      Generation.Status.COMPILE_FAILED -> "compile_failed"
      Generation.Status.RUNTIME_ERROR -> "runtime_error"
    }
    Text("Gen ${g.genNumber}", style = MaterialTheme.typography.bodySmall)
    Text("score ${g.score}", style = MaterialTheme.typography.bodySmall)
    Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
private fun ScoreSparkline(history: List<Generation>) {
  val points = history.reversed().map { it.score }
  val color = MaterialTheme.colorScheme.primary
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(56.dp)
      .clip(RoundedCornerShape(6.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant),
  ) {
    if (points.size >= 2) {
      Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
        val minV = points.min()
        val maxV = points.max()
        val range = (maxV - minV).coerceAtLeast(1)
        val w = size.width
        val h = size.height
        val step = w / (points.size - 1).coerceAtLeast(1)
        for (i in 0 until points.size - 1) {
          val x1 = step * i
          val y1 = h - ((points[i] - minV).toFloat() / range) * h
          val x2 = step * (i + 1)
          val y2 = h - ((points[i + 1] - minV).toFloat() / range) * h
          drawLine(
            color = color,
            start = Offset(x1, y1),
            end = Offset(x2, y2),
            strokeWidth = 3f,
          )
        }
      }
    } else {
      Text(
        "(no data yet)",
        modifier = Modifier.padding(8.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ActionBar(
  uiState: GardenLabUiState,
  onIterate: () -> Unit,
  onPauseToggle: () -> Unit,
  onIntervalChange: (Int) -> Unit,
) {
  var intervalMenuOpen by remember { mutableStateOf(false) }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 8.dp)
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Button(
      onClick = onIterate,
      enabled = !uiState.isIterating,
    ) {
      Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
      Text(" Iterate Now")
    }
    OutlinedButton(onClick = onPauseToggle) {
      Icon(
        imageVector = if (uiState.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
      Text(if (uiState.paused) " Resume" else " Pause")
    }
    Box {
      OutlinedButton(onClick = { intervalMenuOpen = true }) {
        Text("Interval: ${formatInterval(uiState.intervalMin)}")
        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
      }
      DropdownMenu(
        expanded = intervalMenuOpen,
        onDismissRequest = { intervalMenuOpen = false },
      ) {
        IterationScheduler.INTERVAL_CHOICES.forEach { min ->
          DropdownMenuItem(
            text = { Text(formatInterval(min)) },
            onClick = {
              intervalMenuOpen = false
              onIntervalChange(min)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun HintInputRow(onSubmit: (String) -> Unit) {
  var text by remember { mutableStateOf("") }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    TextField(
      value = text,
      onValueChange = { text = it },
      placeholder = { Text("Hint for the agent (e.g. 'focus on roses')") },
      modifier = Modifier.weight(1f),
      singleLine = true,
    )
    Button(
      onClick = {
        if (text.isNotBlank()) {
          onSubmit(text)
          text = ""
        }
      },
    ) {
      Text("Send")
    }
  }
}

private fun formatInterval(minutes: Int): String = when {
  minutes < 60 -> "${minutes}m"
  minutes % 60 == 0 -> "${minutes / 60}h"
  else -> "${minutes}m"
}
