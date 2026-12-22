plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ru.nexos.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "ru.nexos.tv"
        minSdk = 23
        targetSdk = 28
        versionCode = 10
        versionName = "1.9.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
