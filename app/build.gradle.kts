plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.bangsadigital.riosense"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.bangsadigital.riosense"
        minSdk = 26
        targetSdk = 34
        versionCode = 22
        versionName = "1.0.0-beta.22"
        // Head units (and phones used for testing) are ARM. Dropping x86/x86_64 removes ~45 MB of unused
        // native libraries.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        getByName("debug") {
            val customStorePath = System.getenv("RIOSENSE_KEYSTORE_PATH")
            if (!customStorePath.isNullOrBlank()) {
                val ksFile = file(customStorePath)
                require(ksFile.exists() && ksFile.length() > 100L) {
                    "RIOSENSE_KEYSTORE_PATH is missing or invalid: $customStorePath"
                }
                storeFile = ksFile
                storePassword = System.getenv("RIOSENSE_KEYSTORE_PASS") ?: "android"
                keyAlias = System.getenv("RIOSENSE_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("RIOSENSE_KEY_PASS") ?: "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true // BuildConfig.DEBUG gates diagnostic logs (voice transcripts stay out of release logcat)
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.10"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Head units are ARM: drop x86 native libs (also avoids the duplicate x86 libonnxruntime.so)
        jniLibs {
            excludes += listOf("lib/x86/**", "lib/x86_64/**")
        }
    }

    androidResources {
        noCompress += listOf("glb", "gltf", "bin", "onnx")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.02.02")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")

    // On-device Offline Semantic AI (ONNX Runtime Android)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")

    // Offline Neural Wake Word & Speech Engine (statically links its own ORT, zero libonnxruntime.so clash)
    implementation(files("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"))

    // Interactive OpenStreetMap Vector Map Backdrop (OpenGL ES, zero Google Play Services)
    implementation("org.maplibre.gl:android-sdk-opengl:11.13.0")

    // Real-Time 3D Car Renderer (Google Filament + gltfio)
    implementation("com.google.android.filament:filament-android:1.56.0")
    implementation("com.google.android.filament:gltfio-android:1.56.0")
    implementation("com.google.android.filament:filament-utils-android:1.56.0")

}
