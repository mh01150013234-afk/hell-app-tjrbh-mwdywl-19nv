plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hellbuilder.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.hellbuilder.app"
        minSdk = 24
        targetSdk = 34
        // Every build gets a higher versionCode so it installs over the previous one.
        val buildNumber = (project.findProperty("hellVersionCode") ?: "1").toString().toInt()
        versionCode = buildNumber
        versionName = "1.0." + buildNumber
    }

    buildTypes {
        release {
            // Shrinks and obfuscates. The rules in proguard-rules.pro keep the names
            // that are reached by reflection: the JavaScript bridge and the module
            // command handlers.
            isMinifyEnabled = true
            isShrinkResources = true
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

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    // Shell HTTP client for the Telegram connection step. Modules that use it declare it too.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // __MODULE_DEPS__
}
