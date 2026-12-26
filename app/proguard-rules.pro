# Andle OS release rules.
# Release builds now run R8 (minify) so the APK stays a reasonable download size.
# Most protection comes from library consumer rules (Hilt, Room, Compose, WorkManager,
# kotlinx.serialization) plus the manifest keep rules AGP generates automatically.

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Backup payloads are encoded through kotlinx.serialization.
-keep class com.andle.core.common.backup.** { *; }

# WorkManager recreates periodic workers reflectively by class name.
-keep class com.andle.platform.weather.WeatherWorker {
    public <init>(...);
}

# Services the system binds to by manifest name.
-keep class com.andle.platform.notifications.AndleNotificationListenerService { *; }
-keep class com.andle.platform.sidedock.SideDockService { *; }
-keep class com.andle.platform.dynamicbar.DynamicBarOverlayService { *; }

# ML Kit subject segmentation loads its bundled model and native task classes reflectively.
-keep class com.google.mlkit.vision.segmentation.** { *; }
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.mediapipe.**
