package com.google.ai.edge.gallery.phonedata.discovery

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket

class TailscaleDiscovery(
	private val cachedHostProvider: () -> String?,
	private val cacheWriter: (String) -> Unit,
	private val candidateProvider: () -> List<String>,
	private val probe: Probe = TcpProbe(),
) {
	interface Probe {
		suspend fun reachable(host: String, port: Int): Boolean
	}

	suspend fun resolve(port: Int): String? {
		cachedHostProvider()?.let { cached ->
			if (probe.reachable(cached, port)) return cached
		}
		for (candidate in candidateProvider()) {
			if (probe.reachable(candidate, port)) {
				cacheWriter(candidate)
				return candidate
			}
		}
		return null
	}
}

class TcpProbe(private val timeoutMs: Long = 1_000) : TailscaleDiscovery.Probe {
	override suspend fun reachable(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
		withTimeoutOrNull(timeoutMs) {
			runCatching {
				Socket().use { socket ->
					socket.connect(InetSocketAddress(host, port), timeoutMs.toInt())
					socket.isConnected
				}
			}.getOrDefault(false)
		} ?: false
	}
}
