# Keep RioSense Model, Data, Launcher, Voice, USB & Receiver classes
-keep class id.bangsadigital.riosense.model.** { *; }
-keep class id.bangsadigital.riosense.data.** { *; }
-keep class id.bangsadigital.riosense.launcher.** { *; }
-keep class id.bangsadigital.riosense.voice.** { *; }
-keep class id.bangsadigital.riosense.usb.** { *; }
-keep class id.bangsadigital.riosense.receiver.** { *; }

# Keep ONNX Runtime Android JNI classes for offline voice NLU
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Keep Sherpa-ONNX JNI classes for offline wake word & speech recognition
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# Preserve WebView JavascriptInterface bridge methods under R8 minification
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep Google Filament 3D engine & gltfio JNI classes
-keep class com.google.android.filament.** { *; }
-dontwarn com.google.android.filament.**
