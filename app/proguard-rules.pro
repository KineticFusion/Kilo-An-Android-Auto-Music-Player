# KILO v3.9.0 — R8 Full Mode ProGuard Rules (optimized for startup & smaller APK)
# No -dontoptimize flag: lets R8 shrink, inline, and optimize aggressively.

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# Keep Android entry points & components
-keep public class * extends android.app.Application
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.content.BroadcastReceiver

# Keep JNI native bridge methods (libkilomixer.so / Oboe 1.11.2 / libFLAC)
-keep class com.example.kilo.playback.NativeAudioEngine {
    native <methods>;
    public static ** *;
    ** *;
}
-keep class com.example.kilo.karaoke.** {
    native <methods>;
}

# Keep Room databases & entities referenced by reflection
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }

# Kotlinx Serialization (strictly generated serializers only)
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.example.kilo.**$$serializer { *; }
-keepclassmembers class com.example.kilo.** {
    *** Companion;
}

# Keep core data models serialized with Gson/JSON/Room
-keep class com.example.kilo.models.** { *; }
-keep class com.example.kilo.companion.SongItemClean { *; }
-keep class com.example.kilo.ui.sunpop.** { *; }
-keep class com.example.kilo.discovery.spark.** { *; }

# ONNX Runtime
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Google ML Kit (Translate + Language ID)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# NewPipeExtractor / Rhino / OkHttp / SQLite
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-dontwarn org.sqlite.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class org.schabi.newpipe.extractor.** { *; }

# Media3 — only suppress warnings & keep session/service reflection hooks (allows R8 to strip dead codecs!)
-dontwarn androidx.media3.**
-keep class androidx.media3.session.** { *; }
-keepclassmembers class * implements androidx.media3.common.Player { *; }
