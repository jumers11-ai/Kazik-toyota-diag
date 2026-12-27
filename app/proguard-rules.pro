# Keep Room entities and DAOs
-keep class com.kazik.toyotadiag.data.** { *; }
-keep class com.kazik.toyotadiag.catalog.** { *; }

# Kotlin coroutines / metadata
-keepattributes *Annotation*
-keepattributes Signature
-dontwarn kotlinx.coroutines.**

# Compose
-dontwarn androidx.compose.**
