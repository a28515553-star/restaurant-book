plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ibrahim.restaurantscreens"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ibrahim.restaurantscreens"
        minSdk = 21
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
    }

    // Same fixed key as دفتر المطعم (from CI secrets), so updates install over the old copy.
    val keystorePassword = System.getenv("SIGNING_PASSWORD")
    val keystore = rootProject.file("app/signing.keystore")
    val fixedKey = !keystorePassword.isNullOrEmpty() && keystore.exists()
    if (fixedKey) {
        signingConfigs {
            create("fixed") {
                storeFile = keystore
                storePassword = keystorePassword
                keyAlias = "restaurantbook"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        debug {
            if (fixedKey) signingConfig = signingConfigs.getByName("fixed")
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
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Screen side: a small web server the phone talks to, and video playback.
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-ui:$media3")

    // Images on the screens and thumbnails on the phone.
    implementation("io.coil-kt:coil-compose:2.7.0")
}
