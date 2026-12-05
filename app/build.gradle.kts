
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {

    namespace = "com.buggy.colorvisionassist"

    compileSdk = 36

    defaultConfig {

        applicationId = "com.buggy.colorvisionassist"

        minSdk = 26
        targetSdk = 36

        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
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

        sourceCompatibility =
            JavaVersion.VERSION_11

        targetCompatibility =
            JavaVersion.VERSION_11
    }

    kotlinOptions {

        jvmTarget = "11"
    }

    buildFeatures {

        compose = true

        mlModelBinding = true
    }
}

// Prevent duplicate TensorFlow Lite classes.

configurations.configureEach {

    exclude(
        group = "org.tensorflow",
        module = "tensorflow-lite-api"
    )

    exclude(
        group = "org.tensorflow",
        module = "tensorflow-lite"
    )
}

dependencies {

    // Android and Compose

    implementation(
        "androidx.compose.material:material-icons-extended"
    )

    implementation(libs.androidx.core.ktx)

    implementation(
        libs.androidx.lifecycle.runtime.ktx
    )

    implementation(libs.androidx.activity.compose)

    // CameraX

    implementation(libs.androidx.camera.core)

    implementation(libs.androidx.camera.camera2)

    implementation(libs.androidx.camera.lifecycle)

    implementation(libs.androidx.camera.view)

    // Compose UI

    implementation(
        platform(libs.androidx.compose.bom)
    )

    implementation(libs.androidx.ui)

    implementation(libs.androidx.ui.graphics)

    implementation(libs.androidx.ui.tooling.preview)

    implementation(libs.androidx.material3)

    // LiteRT CPU runtime

    implementation(
        "com.google.ai.edge.litert:litert:1.0.1"
    )

    // LiteRT GPU acceleration

    implementation(
        "com.google.ai.edge.litert:litert-gpu:1.0.1"
    )

    implementation(
        "com.google.ai.edge.litert:litert-gpu-api:1.0.1"
    )

    // TensorFlow Lite Support Library

    implementation(
        "org.tensorflow:tensorflow-lite-support:0.4.4"
    )

    // TensorFlow Lite Metadata Library

    implementation(
        "org.tensorflow:tensorflow-lite-metadata:0.4.4"
    )

    // MediaPipe

    implementation(libs.mediapipe.tasks.vision)

    // Permanent Settings Storage

    implementation(
        "androidx.datastore:datastore-preferences:1.1.7"
    )

    // Local Unit Testing

    testImplementation(
        "junit:junit:4.13.2"
    )

    // Android Instrumented Testing

    androidTestImplementation(
        "androidx.test.ext:junit:1.2.1"
    )

    androidTestImplementation(
        "androidx.test.espresso:espresso-core:3.6.1"
    )
}
