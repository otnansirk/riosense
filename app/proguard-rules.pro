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

# Preserve WebView JavascriptInterface bridge methods under R8 minification
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
