package com.lumen.server.phonedata

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.ktor.http.ContentType
import io.ktor.server.application.call
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class PairPayload(
	val host: String,
	val port: Int,
	val token: String,
)

private val json = Json { encodeDefaults = true }

fun Route.phoneDataPairRoutes(host: String, port: Int, token: String) {
	val payload = json.encodeToString(PairPayload(host = host, port = port, token = token))

	route("/api/pair") {

		// Unauthenticated — the pairing payload IS the secret, and the tailnet ACL is
		// the first line of defense. Do not expose this server to the public internet.
		get("/qr") {
			val svg = renderQrSvg(payload, cellPx = 12)
			call.respondText(svg, contentType = ContentType("image", "svg+xml"))
		}

		get("/payload") {
			// Plain-text debug aid: `curl http://desk:8080/api/pair/payload` to see the JSON.
			call.respondText(payload, contentType = ContentType.Application.Json)
		}
	}
}

private fun renderQrSvg(content: String, cellPx: Int): String {
	val matrix: BitMatrix = QRCodeWriter().encode(
		content,
		BarcodeFormat.QR_CODE,
		0, 0,  // 0 lets zxing pick a natural size
		mapOf(
			EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
			EncodeHintType.MARGIN to 2,
		),
	)
	val size = matrix.width
	val viewBox = size * cellPx
	return buildString {
		append("""<?xml version="1.0" encoding="UTF-8"?>""")
		append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $viewBox $viewBox" width="$viewBox" height="$viewBox" shape-rendering="crispEdges">""")
		append("""<rect width="100%" height="100%" fill="white"/>""")
		for (y in 0 until size) {
			for (x in 0 until size) {
				if (matrix.get(x, y)) {
					val px = x * cellPx
					val py = y * cellPx
					append("""<rect x="$px" y="$py" width="$cellPx" height="$cellPx" fill="black"/>""")
				}
			}
		}
		append("</svg>")
	}
}
