# ProGuard rules for Karaoke module consumer
# This file is used by library consumers to keep necessary classes

# Keep KaraokeViewModel and related classes
-keep class com.example.kilo.karaoke.KaraokeViewModel { *; }
-keep class com.example.kilo.karaoke.KaraokeViewModel$Factory { *; }
-keep class com.example.kilo.karaoke.KaraokeScreen { *; }
-keep class com.example.kilo.karaoke.KaraokeRecorder { *; }
-keep class com.example.kilo.karaoke.KaraokeRecording { *; }
-keep class com.example.kilo.karaoke.VocalSeparator { *; }
-keep class com.example.kilo.karaoke.Sing { *; }

# Keep data classes
-keep class com.example.kilo.karaoke.KaraokeSong { *; }
-keep class com.example.kilo.karaoke.LyricLine { *; }
-keep class com.example.kilo.karaoke.LyricWord { *; }

# Keep ONNX Runtime classes
-keep class ai.onnxruntime.** { *; }

# Keep Media3 classes
-keep class androidx.media3.** { *; }

# Keep Room entities
-keep class com.example.kilo.karaoke.** { *; }