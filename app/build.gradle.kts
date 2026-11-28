plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "false")
}

android {
    namespace = "com.orin.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.orin.app"
        minSdk = 35
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        // mlModelBinding disabled — EmbeddingEngine loads the .tflite manually via MappedByteBuffer.
        // The auto-generated binding class requires litert-support (TensorBuffer/Model) which
        // conflicts with litert-support-api (duplicate namespace). Manual loading avoids this.
        mlModelBinding = false
    }


    // Required: LiteRT-LM ships native .so files
    packaging {
        jniLibs.useLegacyPackaging = true
    }

    // Include .tflite model files from src/main/ml as raw assets
    androidResources {
        noCompress += "tflite"
    }

    sourceSets {
        getByName("main") {
            assets {
                srcDirs("src/main/assets", "src/main/ml")
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.room.ktx)

    // ONNX Runtime for Embedding
    implementation("com.microsoft.onnxruntime:onnxruntime-android:latest.release")

    // ML Kit & MediaPipe
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.0")
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.tensorflow.lite.metadata)
    // tensorflow-lite-support transitively pulls litert-support which conflicts with
    // litert-support-api (both declare namespace org.tensorflow.lite.support).
    implementation(libs.tensorflow.lite.support) {
        exclude(group = "com.google.ai.edge.litert", module = "litert-support")
    }
    // TFLite base runtime — exposes org.tensorflow.lite.Interpreter for EmbeddingEngine.
    // Exclude litert-support for the same namespace collision reason above.
    implementation(libs.tensorflow.lite) {
        exclude(group = "com.google.ai.edge.litert", module = "litert-support")
    }
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Hilt
    implementation(libs.bundles.hilt.impl)
    ksp(libs.hilt.compiler)
    ksp(libs.hilt.ext.compiler)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // DataStore
    implementation(libs.datastore.preferences)

    // Navigation
    implementation(libs.navigation.compose)

    // Kotlin Serialization
    implementation(libs.kotlinx.serialization.json)

    // WorkManager (already in hilt-impl bundle, but adding explicitly as requested)
    implementation(libs.work.runtime.ktx)

    // MediaPipe Tasks (EmbeddingGemma)
    implementation(libs.mediapipe.tasks.text)

    // Splash Screen
    implementation(libs.core.splashscreen)

    // Google Fonts (Hanken Grotesk)
    implementation(libs.compose.ui.text.google.fonts)

    // ─── Tech Spike: InferenceEngineTester ───────────────────────────────────
    // LiteRT-LM: Google's on-device LLM runtime
    implementation(libs.litertlm.android)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // ViewModel + Compose integration
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    // ─────────────────────────────────────────────────────────────────────────

    // extra icons
    implementation(libs.androidx.compose.material.icons.extended)

    // coil
    implementation(libs.coil.compose)
}
