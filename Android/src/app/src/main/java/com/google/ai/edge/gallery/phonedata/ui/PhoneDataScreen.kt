package com.google.ai.edge.gallery.phonedata.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.R
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneDataScreen(
	onBack: () -> Unit,
	viewModel: PhoneDataViewModel = koinViewModel(),
) {
	val state by viewModel.state.collectAsState()
	val context = LocalContext.current

	val multiPermission = rememberLauncherForActivityResult(
		ActivityResultContracts.RequestMultiplePermissions()
	) { viewModel.refresh() }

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
							val perms = PhoneDataViewModel.runtimePermissionsFor(row.source)
							if (perms.isNotEmpty()) {
								multiPermission.launch(perms.toTypedArray())
							} else when (row.source) {
								"usagestats" -> context.startActivity(
									Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
										.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
								)
								"notification" -> context.startActivity(
									Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
										.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
								)
								"clipboard" -> { /* no grant — needs foreground use */ }
								else -> context.startActivity(
									Intent(
										Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
										Uri.fromParts("package", context.packageName, null),
									).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
								)
							}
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
			if (row.backfillRunning) {
				Text(
					"Backfilling… ${row.backfillEnqueued} rows enqueued",
					style = MaterialTheme.typography.bodySmall,
					color = MaterialTheme.colorScheme.primary,
				)
			} else if (row.backfillEnqueued > 0) {
				Text(
					"Backfill done · ${row.backfillEnqueued} rows enqueued",
					style = MaterialTheme.typography.bodySmall,
				)
			}
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				if (!row.permissionGranted) Button(onClick = onGrant) { Text("Grant") }
				if (row.permissionGranted) Button(
					onClick = onBackfill,
					enabled = !row.backfillRunning,
				) { Text(if (row.backfillRunning) "Backfilling…" else "Backfill") }
			}
		}
	}
}

@Composable
private fun PairingCard(onPair: (host: String, port: Int, token: String, deviceId: String) -> Unit) {
	val context = LocalContext.current
	var host by remember { mutableStateOf("") }
	var token by remember { mutableStateOf("") }
	var deviceId by remember { mutableStateOf("fold7") }
	var scanError by remember { mutableStateOf<String?>(null) }

	Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
		Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
			Text("Pair with desktop", style = MaterialTheme.typography.titleSmall)
			Text(
				"Tap Scan QR and point at your desktop's browser showing http://<tailnet>:8080/api/pair/qr",
				style = MaterialTheme.typography.bodySmall,
			)
			Button(
				onClick = {
					val scanner = GmsBarcodeScanning.getClient(
						context,
						GmsBarcodeScannerOptions.Builder()
							.setBarcodeFormats(Barcode.FORMAT_QR_CODE)
							.build(),
					)
					scanner.startScan()
						.addOnSuccessListener { barcode ->
							val raw = barcode.rawValue
							if (raw.isNullOrBlank()) {
								scanError = "QR code was empty"
								return@addOnSuccessListener
							}
							runCatching {
								val parsed = Json { ignoreUnknownKeys = true }
									.decodeFromString(ScannedPairPayload.serializer(), raw)
								host = parsed.host
								token = parsed.token
								onPair(parsed.host.trim(), parsed.port, parsed.token.trim(), deviceId.trim())
								scanError = null
							}.onFailure {
								scanError = "QR payload not recognized: ${it.message}"
							}
						}
						.addOnFailureListener { e -> scanError = "Scan failed: ${e.message}" }
						.addOnCanceledListener { /* user cancelled — no-op */ }
				},
				modifier = Modifier.fillMaxWidth(),
			) {
				Text("Scan QR")
			}
			scanError?.let {
				Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
			}
			Text("— or enter manually —", style = MaterialTheme.typography.bodySmall)
			OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host (MagicDNS)") }, modifier = Modifier.fillMaxWidth())
			OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Bearer token") }, modifier = Modifier.fillMaxWidth())
			OutlinedTextField(value = deviceId, onValueChange = { deviceId = it }, label = { Text("Device ID") }, modifier = Modifier.fillMaxWidth())
			Button(onClick = { onPair(host.trim(), 8080, token.trim(), deviceId.trim()) }) { Text("Save") }
		}
	}
}

@Serializable
private data class ScannedPairPayload(
	val host: String,
	val port: Int,
	val token: String,
)
