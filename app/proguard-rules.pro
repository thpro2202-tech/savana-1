# Savanna Strike — Release 1.0.0 R8 / ProGuard rules

# Preserve line numbers for crash diagnostics while hiding original file paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve generic signatures, annotations, and Retrofit/Moshi metadata
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# Moshi & generated @JsonClass adapters
-keepclassmembers class * {
    @com.squareup.moshi.Json <fields>;
}
-keep class **JsonAdapter { *; }
-keep class com.squareup.moshi.** { *; }
-dontwarn com.squareup.moshi.**
-keep @com.squareup.moshi.JsonClass class * { *; }

# Keep Kotlin reflection metadata used by KotlinJsonAdapterFactory fallback
-keep class kotlin.Metadata { *; }

# Retrofit & OkHttp
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Preserve enums used in serialization and saved preferences
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep core save and API DTO classes safe under shrinking
-keep class com.example.game.offline.PlayerSaveData { *; }
-keep class com.example.game.network.**Dto { *; }
-keep class com.example.game.network.**Request { *; }
-keep class com.example.game.network.**Response { *; }
-keep class com.example.game.network.Out*Msg { *; }
-keep class com.example.game.content.**Dto { *; }

# Remove verbose debug/info Android logs from release builds if ever introduced
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
