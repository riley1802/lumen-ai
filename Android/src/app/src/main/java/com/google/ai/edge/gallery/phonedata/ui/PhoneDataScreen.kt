package com.google.ai.edge.gallery.phonedata.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.R
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneDataScreen(
	onBack: () -> Unit,
	viewModel: PhoneDataViewModel = koinViewModel(),
) {
	val state by viewModel.state.collectAsState()

	val smsPermission = rememberLauncherForActivityResult(
		ActivityResultContracts.RequestPermission()
	) { granted -> if (granted) viewModel.refresh() }

	Scaffold(
		topBar = {
			TopAppBar(title = { Text(stringResource(R.string.phonedata_title)) })
		},
	) { padding ->
		Column(
			modifier = Modifier
				.fillMaxSize()
				.padding(padding)
				.padding(16.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {

			if (!state.pairing.isPaired) {
				PairingCard(onPair = { host, port, token, deviceId ->
					viewModel.savePairing(host, port, token, deviceId)
				})
			} else {
				Text("Paired with ${state.pairing.host}", style = MaterialTheme.typography.bodyMedium)
			}

			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				Button(onClick = { viewModel.syncNow() }) { Text(stringResource(R.string.phonedata_sync_now)) }
				Button(onClick = { viewModel.startForegroundService() }) { Text("Start service") }
			}

			Text("Sources", style = MaterialTheme.typography.titleMedium)
			LazyColumn(
				modifier = Modifier
					.fillMaxWidth()
					.height(280.dp),
				verticalArrangement = Arrangement.spacedBy(8.dp),
			) {
				items(state.rows) { row ->
					SourceCard(
						row = row,
						onGrant = {
							if (row.source == "sms") smsPermission.launch(android.Manifest.permission.READ_SMS)
						},
						onBackfill = { viewModel.backfill(row.source) },
					)
				}
			}

			Spacer(Modifier.height(8.dp))

			Text("Recent events (local outbox)", style = MaterialTheme.typography.titleMedium)
			LazyColumn(
				modifier = Modifier
					.fillMaxWidth()
					.fillMaxSize(),
				verticalArrangement = Arrangement.spacedBy(4.dp),
			) {
				items(state.recentEvents) { e ->
					Card(shape = RoundedCornerShape(8.dp)) {
						Column(modifier = Modifier.padding(8.dp)) {
							Text("${e.source} · ${e.eventHash.take(8)}", style = MaterialTheme.typography.labelSmall)
							Text(e.payloadJson, style = MaterialTheme.typography.bodySmall, maxLines = 2)
						}
					}
				}
			}
		}
	}
}

@Composable
private fun SourceCard(
	row: SourceRow,
	onGrant: () -> Unit,
	onBackfill: () -> Unit,
) {
	Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
		Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
			Text(row.label, style = MaterialTheme.typography.titleSmall)
			Text(
				if (row.permissionGranted) "Permission granted · ${row.collectorState}"
				else "Permission missing",
				style = MaterialTheme.typography.bodySmall,
			)
			Text("${row.pendingLocal} pending · ${row.totalRemote ?: "?"} on desktop")
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				if (!row.permissionGranted) Button(onClick = onGrant) { Text("Grant") }
				if (row.permissionGranted) Button(onClick = onBackfill) { Text("Backfill") }
			}
		}
	}
}

@Composable
private fun PairingCard(onPair: (host: String, port: Int, token: String, deviceId: String) -> Unit) {
	var host by remember { mutableStateOf("") }
	var token by remember { mutableStateOf("") }
	var deviceId by remember { mutableStateOf("fold7") }
	Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
		Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Text("Pair with desktop", style = MaterialTheme.typography.titleSmall)
			OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host (MagicDNS)") }, modifier = Modifier.fillMaxWidth())
			OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Bearer token") }, modifier = Modifier.fillMaxWidth())
			OutlinedTextField(value = deviceId, onValueChange = { deviceId = it }, label = { Text("Device ID") }, modifier = Modifier.fillMaxWidth())
			Button(onClick = { onPair(host.trim(), 8080, token.trim(), deviceId.trim()) }) { Text("Save") }
		}
	}
}
