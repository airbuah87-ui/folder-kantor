plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.magang.folderkantor"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.magang.folderkantor"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "0.6.4-poc"
    }

    buildTypes {
        release {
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
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.2")
    // v5: isolasi per tab — profil bernama AndroidX WebKit (ProfileStore).
    implementation("androidx.webkit:webkit:1.12.1")
}
