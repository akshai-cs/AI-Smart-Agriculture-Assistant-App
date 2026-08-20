plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.chaquo.python")
}

android {

    namespace = "com.agri.assistant"
    compileSdk = 34

    defaultConfig {

        applicationId = "com.agri.assistant"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        ndk {
            abiFilters += listOf(
                "armeabi-v7a",
                "arm64-v8a",
                "x86",
                "x86_64"
            )
        }
    }

    buildTypes {

        release {
            isMinifyEnabled = false

            proguardFiles(
                getDefaultProguardFile(
                    "proguard-android-optimize.txt"
                ),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        viewBinding = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // NEW syntax instead of deprecated aaptOptions
    androidResources {
        noCompress += "tflite"
    }
}

// THIS MUST BE OUTSIDE android{}
chaquopy {

    defaultConfig {

        pip {

            install("numpy")
            install("pandas")
            install("scikit-learn")
        }
    }
}

dependencies {

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")

    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.cardview:cardview:1.0.0")

    implementation("androidx.recyclerview:recyclerview:1.3.2")

    val cameraxVersion = "1.3.1"

    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // TensorFlow Lite
    implementation("org.tensorflow:tensorflow-lite:2.17.0")

    // ML Kit Text Recognition (offline, bundled model)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // PDFBox Android port for embedded text extraction (offline, no AWT)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")

    // Coroutines for ML Kit
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
}