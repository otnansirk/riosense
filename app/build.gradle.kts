plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Version comes from the git tag in CI (`-PversionName=1.0.0-beta.25`); this default is only for local builds.
// Bump it after each tag so local builds stay ahead of the last release.
val appVersionName: String = (findProperty("versionName") as String?)
    ?.removePrefix("v")?.takeIf { it.isNotBlank() }
    ?: "1.0.0-beta.25"

// Monotonic versionCode derived from the name: M*1_000_000 + m*10_000 + p*100 + (pre-release number, or 99 for stable).
// So 1.0.0-beta.25 = 1_000_025 and stable 1.0.0 = 1_000_099, which installs over any 1.0.0 beta.
val appVersionCode: Int = (findProperty("versionCode") as String?)?.toIntOrNull() ?: run {
    val m = Regex("""^(\d+)\.(\d+)\.(\d+)(?:-[A-Za-z]+\.?(\d+))?""").find(appVersionName)
        ?: error("versionName '$appVersionName' is not semver (expected e.g. 1.0.0-beta.25)")
    val (major, minor, patch, pre) = m.destructured
    major.toInt() * 1_000_000 + minor.toInt() * 10_000 + patch.toInt() * 100 + (pre.toIntOrNull() ?: 99)
}

android {
    namespace = "id.bangsadigital.riosense"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.bangsadigital.riosense"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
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
