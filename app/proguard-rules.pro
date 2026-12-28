# ProGuard rules for RafiNet Release Build

# Preserve SSHJ and Bouncy Castle cryptographic classes and providers
-keep class net.schmizz.sshj.** { *; }
-dontwarn net.schmizz.sshj.**
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-keep class com.hierynomus.** { *; }
-dontwarn com.hierynomus.**

# SLF4J logger fallback
-dontwarn org.slf4j.**
-keep class org.slf4j.** { *; }

# WireGuard GoBackend & Native JNI
-keep class com.wireguard.android.backend.** { *; }
-dontwarn com.wireguard.android.backend.**
-keep class com.wireguard.config.** { *; }
-dontwarn com.wireguard.config.**
-keep class com.wireguard.crypto.** { *; }
-dontwarn com.wireguard.crypto.**

# Preserve JNI Native Methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep models, entities and data classes
-keep class com.rafiullah.rafinet.core.model.** { *; }
-keepclassmembers class com.rafiullah.rafinet.core.model.** { *; }
-keep class com.rafiullah.rafinet.data.remote.** { *; }

# Room Database
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keep class com.rafiullah.rafinet.core.database.** { *; }

# OkHttp & Moshi
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**
-keep class com.squareup.moshi.** { *; }
-dontwarn com.squareup.moshi.**
