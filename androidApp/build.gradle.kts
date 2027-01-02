plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.quranmushaf.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mushaflive.android"
        minSdk = 24
        targetSdk = 36
        versionCode = 6
        versionName = "2.3.1"
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("RELEASE_KEYSTORE_PATH")
                ?: "${System.getProperty("user.home")}/.keystores/quran-mushaf-release.jks"
            val keystoreFile = file(keystorePath)
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: "quranmushaf2026"
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "quranmushaf"
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: "quranmushaf2026"
            }
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            val relConfig = signingConfigs.getByName("release")
            signingConfig = if (relConfig.storeFile?.exists() == true) {
                relConfig
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:core-model"))
    implementation(project(":core:core-text"))
    implementation(project(":core:core-database"))
    implementation(project(":core:core-alignment"))
    implementation(project(":core:core-audio"))
    implementation(project(":designsystem"))
    implementation(project(":feature:feature-mushaf"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.common)

    // Offline Quran-specialized streaming recitation engine (MIT)
    implementation("dev.tilawa:tilawa-android:3.1.0")

    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
}
