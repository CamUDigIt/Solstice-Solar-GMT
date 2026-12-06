plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.solstice.gmt"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.solstice.gmt"
        minSdk = 33
        targetSdk = 36
        versionCode = 22
        versionName = "3.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }
}

dependencies {
    implementation("androidx.wear.protolayout:protolayout:1.2.0")
    implementation("androidx.wear.protolayout:protolayout-material:1.2.0")
    implementation("androidx.wear.tiles:tiles:1.4.0")
    implementation("androidx.wear.watchface:watchface-complications-data-source:1.2.1")
    implementation("androidx.wear:wear:1.3.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("com.google.guava:guava:33.3.1-android")
}
