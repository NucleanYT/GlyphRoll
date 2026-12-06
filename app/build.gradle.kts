plugins {
    id("com.android.application")
}

android {
    namespace = "com.nuclean.glyphroll"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nuclean.glyphroll"
        minSdk = 34 // Nothing's Glyph SDK needs Android 14+
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Nothing's Glyph Matrix SDK (.aar) goes in app/libs/ — any file name works.
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
}
