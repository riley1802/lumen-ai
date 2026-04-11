package com.google.ai.edge.gallery.phonedata.discovery

import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TailscaleDiscoveryTest {

	@Test
	fun `resolve uses cached host when probe succeeds`() = runTest {
		val cached = "desk.tailnet.ts.net"
		val probe = ProbeStub(reachable = setOf(cached))
		val discovery = TailscaleDiscovery(
			cachedHostProvider = { cached },
			cacheWriter = { },
			candidateProvider = { listOf("a", "b", "c") },
			probe = probe,
		)
		assertEquals(cached, discovery.resolve(8080))
	}

	@Test
	fun `resolve falls through candidates when cache fails`() = runTest {
		var savedHost: String? = null
		val probe = ProbeStub(reachable = setOf("c"))
		val discovery = TailscaleDiscovery(
			cachedHostProvider = { "stale.host" },
			cacheWriter = { savedHost = it },
			candidateProvider = { listOf("a", "b", "c") },
			probe = probe,
		)
		assertEquals("c", discovery.resolve(8080))
		assertEquals("c", savedHost)
	}

	@Test
	fun `resolve returns null when nothing is reachable`() = runTest {
		val probe = ProbeStub(reachable = emptySet())
		val discovery = TailscaleDiscovery(
			cachedHostProvider = { null },
			cacheWriter = { },
			candidateProvider = { listOf("a", "b") },
			probe = probe,
		)
		assertNull(discovery.resolve(8080))
	}

	private class ProbeStub(private val reachable: Set<String>) : TailscaleDiscovery.Probe {
		override suspend fun reachable(host: String, port: Int): Boolean = host in reachable
	}
}
