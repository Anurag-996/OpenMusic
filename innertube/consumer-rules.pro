# Consumer ProGuard / R8 rules for :innertube

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep kotlinx.serialization generated serializers for InnerTube models
-keep @kotlinx.serialization.Serializable class com.openmusic.innertube.** { *; }
-keepclassmembers class com.openmusic.innertube.** {
    *** Companion;
}
-keepclasseswithmembers class com.openmusic.innertube.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform integrations
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
