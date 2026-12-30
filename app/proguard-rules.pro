# OpenMusic R8 / ProGuard release rules

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization
-keep @kotlinx.serialization.Serializable class com.openmusic.** { *; }
-keepclassmembers class com.openmusic.** {
    *** Companion;
}
-keepclasseswithmembers class com.openmusic.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.openmusic.**$$serializer { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-dontwarn kotlinx.serialization.**

# Zemer Cipher (WebView / JS bridge & reflection)
-keep class com.zemer.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Media3 / ExoPlayer & Android Auto MediaLibraryService
-keep class com.openmusic.app.playback.service.OpenMusicPlaybackService { *; }
-dontwarn androidx.media3.**

# OkHttp & Coil
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn coil.**
-dontwarn dev.chrisbanes.haze.**

# Timber
-dontwarn org.jetbrains.annotations.**
