package com.google.ai.edge.gallery.phonedata.pairing

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class PairingState(
	val host: String?,
	val port: Int,
	val token: String?,
	val deviceId: String?,
) {
	val isPaired: Boolean get() = !host.isNullOrBlank() && !token.isNullOrBlank()
}

class PairingStore(context: Context) {

	private val prefs = EncryptedSharedPreferences.create(
		context,
		"phonedata_pairing",
		MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
		EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
		EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
	)

	fun read(): PairingState = PairingState(
		host = prefs.getString(KEY_HOST, null),
		port = prefs.getInt(KEY_PORT, 8080),
		token = prefs.getString(KEY_TOKEN, null),
		deviceId = prefs.getString(KEY_DEVICE_ID, null),
	)

	fun save(host: String, port: Int, token: String, deviceId: String) {
		prefs.edit()
			.putString(KEY_HOST, host)
			.putInt(KEY_PORT, port)
			.putString(KEY_TOKEN, token)
			.putString(KEY_DEVICE_ID, deviceId)
			.apply()
	}

	fun clear() {
		prefs.edit().clear().apply()
	}

	private companion object {
		const val KEY_HOST = "host"
		const val KEY_PORT = "port"
		const val KEY_TOKEN = "token"
		const val KEY_DEVICE_ID = "device_id"
	}
}
