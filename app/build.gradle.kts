plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android") version "2.1.10"
}
android {
    namespace = "it.paolo.ruotadellafortunatv"
    compileSdk = 35
    defaultConfig {
        applicationId = "it.paolo.ruotadellafortunatv"
        minSdk = 23
        targetSdk = 28
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
