plugins {
    id("com.android.application")
}

android {
    namespace = "hr.fer.aaobdii"
    compileSdk = 36
    enableKotlin = false

    defaultConfig {
        applicationId = "hr.fer.aaobdii"
        minSdk = 23 // Car App Library needs 23+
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

dependencies {
    implementation("androidx.car.app:app:1.7.0")
    // Android Auto (phone projection) specific parts
    implementation("androidx.car.app:app-projected:1.7.0")
}
