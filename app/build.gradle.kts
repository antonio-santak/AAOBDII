plugins {
    id("com.android.application")
}

android {
    namespace = "hr.fer.aaobdii"
    compileSdk = 36
    enableKotlin = false

    defaultConfig {
        applicationId = "hr.fer.aaobdii"
        minSdk = 17
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
