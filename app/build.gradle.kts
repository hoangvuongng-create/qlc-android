plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "vn.qlc.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "vn.qlc.mobile"
        minSdk = 26
        ndk { abiFilters += listOf("arm64-v8a") }
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"
    }

    sourceSets { getByName("main") { jniLibs.srcDirs("libs") } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation(files("libs/Android_SDK_E300_V1.01.02PRO.jar"))
}
