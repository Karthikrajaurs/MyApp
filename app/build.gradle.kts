plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.vosk"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.vosk"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        viewBinding = true
    }

    sourceSets["main"].assets.srcDirs("src/main/assets")

    packaging {
        jniLibs.useLegacyPackaging = true

        jniLibs {
            pickFirsts.add("lib/armeabi-v7a/libjnidispatch.so")
            pickFirsts.add("lib/arm64-v8a/libjnidispatch.so")
            pickFirsts.add("lib/x86/libjnidispatch.so")
            pickFirsts.add("lib/x86_64/libjnidispatch.so")
            pickFirsts.add("lib/*/libvosk.so")
        }

        resources.excludes += "META-INF/*.kotlin_module"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        jvmToolchain(17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")

    // Vosk
    implementation("com.alphacephei:vosk-android:0.3.47")
    implementation("net.java.dev.jna:jna:5.13.0@aar")

    // Coroutines for async file processing
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")

    // Media3 (ExoPlayer) for MP3 decoding
    implementation("androidx.media3:media3-exoplayer:1.2.0")
    implementation("androidx.media3:media3-decoder:1.2.0")
}