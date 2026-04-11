# R8 / ProGuard rules for the app module.
#
# The main "release" buildType in build.gradle.kts has minification disabled,
# so these rules only take effect for the "releaseCompact" buildType that we
# use to ship distributable APKs.

# SLF4J's 1.x API references a binding class that's supplied by a separate
# jar at runtime. R8 doesn't need to see it to produce a working app.
-dontwarn org.slf4j.impl.StaticLoggerBinder
-dontwarn org.slf4j.**

# Kotlin metadata parsing can emit benign warnings with newer kotlinc versions.
-dontwarn kotlin.**
-dontwarn kotlinx.**

# Keep Kotlin metadata so reflection-based libraries (serialization, Koin) work.
-keep class kotlin.Metadata { *; }
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# Koin uses reflection on class names.
-keep class org.koin.** { *; }
-dontwarn org.koin.**

# kotlinx.serialization: keep the generated serializers and companion objects.
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <methods>;
}
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities + DAOs — keep annotated classes and their fields.
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class androidx.room.** { *; }

# Compose runtime internals that R8 sometimes flags.
-dontwarn androidx.compose.**

# LiteRT-LM native bridge.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# TensorFlow Lite GMS client.
-keep class com.google.android.gms.tflite.** { *; }
-dontwarn com.google.android.gms.tflite.**

# WorkManager worker classes are instantiated by reflection.
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class * extends androidx.work.CoroutineWorker { <init>(...); }

# Keep ViewModels (Koin + koin-compose instantiates via reflection).
-keep class * extends androidx.lifecycle.ViewModel { <init>(...); }

# Ignore any remaining missing refs from 3rd-party libs — we've listed the
# categories above; this is the safety net.
-ignorewarnings
