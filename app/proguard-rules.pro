# Keep Kilo entry points, JNI/native callbacks, and Kotlinx Serialization models
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

-keep class com.example.kilo.** { *; }
-keepclassmembers class com.example.kilo.** { *; }

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.example.kilo.**$$serializer { *; }
-keepclassmembers class com.example.kilo.** {
    *** Companion;
}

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

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
