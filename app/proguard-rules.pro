# Andle OS release rules.
# Minification is disabled for the initial release build type, so these rules mostly
# protect Room, Hilt and kotlinx.serialization if minification is enabled later.

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class com.andle.core.common.backup.** { *; }
