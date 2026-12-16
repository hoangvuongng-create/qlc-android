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
        targetSdk = 30
        versionCode = 5
        versionName = "0.4.2"
    }

    signingConfigs {
        create("stable") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (!System.getenv("ANDROID_KEYSTORE_PATH").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("stable")
            }
        }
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
