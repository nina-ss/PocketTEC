plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.tecapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.tecapp"
        // API 31 (Android 12): full GNSS tracking can be requested per app, without developer options.
        minSdk = 31
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.mpandroidchart)

    testImplementation(libs.junit)
}
