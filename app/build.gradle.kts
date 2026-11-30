plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.tecapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.tecapp"
        // API 30 (Android 11) is needed for the full set of GnssMeasurement fields we record.
        minSdk = 30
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
