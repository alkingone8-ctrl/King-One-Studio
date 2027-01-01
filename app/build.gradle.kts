plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.alkingone.studio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.alkingone.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.2.0-local-storyboard"
    }

    buildTypes { release { isMinifyEnabled = false } }
}
