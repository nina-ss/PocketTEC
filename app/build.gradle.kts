import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Release signing: keystore.properties (repo root, never committed) holds only the key's location
// and alias. The password is never stored: it comes from the POCKETTEC_KEY_PASSWORD environment
// variable, set only for the release command. Without both, release builds are left unsigned.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.example.tecapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.nina_ss.pockettec"
        // API 31 (Android 12): full GNSS tracking can be requested per app, without developer options.
        minSdk = 31
        targetSdk = 36
        versionCode = 3
        versionName = "0.1"
    }

    signingConfigs {
        val keyPassword = System.getenv("POCKETTEC_KEY_PASSWORD")
        if (keystoreProps.containsKey("storeFile") && !keyPassword.isNullOrEmpty()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keyPassword
                keyAlias = keystoreProps.getProperty("keyAlias")
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
