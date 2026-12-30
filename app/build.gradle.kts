plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.ibrahim.restaurantbook"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ibrahim.restaurantbook"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "5.3"
    }

    // A fixed key (from CI secrets), so each new APK installs over the previous one and keeps
    // the phone's data. Without the secrets the build falls back to the default debug key.
    val keystorePassword = System.getenv("SIGNING_PASSWORD")
    val keystore = file("signing.keystore")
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
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    // The Claude SDK's jars carry license/manifest files with the same names.
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/versions/9/module-info.class",
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    // Reads photos of invoices and daily sheets (Claude vision).
    implementation("com.anthropic:anthropic-java:3.27.0")
}
