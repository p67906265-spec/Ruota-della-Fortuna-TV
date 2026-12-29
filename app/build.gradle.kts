plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "it.paolo.ruotadellafortunatv"
    compileSdk = 35
    defaultConfig {
        applicationId = "it.paolo.ruotadellafortunatv"
        minSdk = 23
        targetSdk = 28
        versionCode = 22
        versionName = "3.1"
    }
    // firma fissa: gli aggiornamenti si installano sopra la versione precedente
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
