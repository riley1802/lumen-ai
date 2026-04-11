plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.compose.multiplatform)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.kotlin.serialization)
}

kotlin {
	jvm()
	sourceSets {
		val jvmMain by getting {
			dependencies {
				implementation(project(":shared"))
				implementation(compose.desktop.currentOs)
				implementation(compose.material3)
				implementation(compose.materialIconsExtended)
				implementation(libs.koin.core)
				implementation(libs.koin.compose)
				implementation(libs.kotlinx.coroutines.swing)
				implementation(libs.kotlinx.serialization.json)
				implementation(libs.ktor.client.core)
				implementation(libs.ktor.client.cio)
				implementation(libs.ktor.client.content.negotiation)
				implementation(libs.ktor.serialization.kotlinx.json)
			}
		}
	}
}

compose.desktop {
	application {
		mainClass = "com.lumen.desktop.MainKt"
		nativeDistributions {
			targetFormats(
				org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb,
				org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
			)
			packageName = "Lumen"
			packageVersion = "1.0.0"
			description = "On-device AI, everywhere it matters."
		}
	}
}
