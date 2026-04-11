package com.google.ai.edge.gallery.phonedata.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NetworkMode { OFFLINE, CELLULAR, WIFI }

class NetworkModeController(context: Context) {

	private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
	private val _mode = MutableStateFlow(currentMode())
	val mode: StateFlow<NetworkMode> = _mode.asStateFlow()

	private val callback = object : ConnectivityManager.NetworkCallback() {
		override fun onAvailable(network: Network) { _mode.value = currentMode() }
		override fun onLost(network: Network) { _mode.value = currentMode() }
		override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
			_mode.value = currentMode()
		}
	}

	fun start() {
		cm.registerNetworkCallback(
			NetworkRequest.Builder()
				.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
				.build(),
			callback,
		)
	}

	fun stop() {
		runCatching { cm.unregisterNetworkCallback(callback) }
	}

	private fun currentMode(): NetworkMode {
		val active = cm.activeNetwork ?: return NetworkMode.OFFLINE
		val caps = cm.getNetworkCapabilities(active) ?: return NetworkMode.OFFLINE
		return when {
			caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkMode.WIFI
			caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkMode.CELLULAR
			else -> NetworkMode.OFFLINE
		}
	}
}
