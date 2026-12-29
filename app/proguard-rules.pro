# ProGuard / R8 Rules for Apple TV Android App

# Keep Embedded Rust Native JNI Engine (libapex_stream.so)
-keep class com.appletv.clone.nativebridge.** { *; }

# Keep LibVLC C++ JNI Methods
-keep class org.videolan.libvlc.** { *; }
-keepclassmembers class * {
    native <methods>;
}

# Keep Media3 ExoPlayer Decoders & Renderers
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.common.** { *; }
-keep class androidx.media3.session.** { *; }

# Keep Coil ImageLoader & Data Fetchers
-keep class coil.** { *; }
-keep class io.coilkt.** { *; }
-dontwarn coil.**
-dontwarn io.coilkt.**

# Keep EncryptedSharedPreferences & Security Crypto
-keep class androidx.security.crypto.** { *; }

# Keep LiquidDroid & Glasmio UI Components
-keep class dev.liquiddroid.** { *; }
-keep class io.github.neoruaa.glasmio.** { *; }

# Keep Model Data Classes for JSON Serialization
-keepclassmembers class com.appletv.clone.data.** { *; }
-keep class com.appletv.clone.data.** { *; }
