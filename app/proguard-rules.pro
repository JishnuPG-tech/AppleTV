# Keep LibVLC native/JNI classes
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**

# Keep Media3 ExoPlayer & Session classes
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep AndroidX Security Crypto
-keep class androidx.security.crypto.** { *; }
-dontwarn com.google.crypto.tink.**

# Strip verbose/debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
