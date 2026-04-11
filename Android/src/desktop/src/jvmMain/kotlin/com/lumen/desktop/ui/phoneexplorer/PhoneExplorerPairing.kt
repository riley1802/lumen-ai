package com.lumen.desktop.ui.phoneexplorer

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PhoneExplorerPairing(val host: String, val port: Int, val token: String)

fun loadPhoneExplorerPairing(): PhoneExplorerPairing? {
	val envHost = System.getenv("LUMEN_HOST")
	val envPort = System.getenv("LUMEN_PORT")?.toIntOrNull()
	val envToken = System.getenv("LUMEN_TOKEN")
	if (envHost != null && envPort != null && envToken != null) {
		return PhoneExplorerPairing(envHost, envPort, envToken)
	}
	val fileJson = File(System.getProperty("user.home"), ".lumen/pairing.json")
	if (!fileJson.isFile) return null
	return runCatching { Json.decodeFromString<PhoneExplorerPairing>(fileJson.readText()) }.getOrNull()
}
