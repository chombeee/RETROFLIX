plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.chombb.retroflix"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.chombb.retroflix"
        minSdk = 21
        targetSdk = 34
        versionCode = 34
        versionName = "0.8.16"
        ndk {
            // Every CPU type Android TVs use; the matching cores are downloaded (BuiltinCores.ABI).
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    // One fixed signing key for every build. Android refuses an update signed with another key
    // ("App not installed"), and the PC's debug key changes when Android Studio / the SDK is
    // reinstalled or the app is built on another PC. build.bat copies this PC's debug key into
    // keystore/retroflix.jks once; keep that file (back it up) and every later build matches.
    val fixedKey = rootProject.file("keystore/retroflix.jks")
    signingConfigs {
        if (fixedKey.isFile) {
            create("retroflix") {
                storeFile = fixedKey
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal-use build: the fixed key above if present, else the PC's debug key.
            signingConfig = signingConfigs.findByName("retroflix") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // APK is named after its version (v0.6.0.apk), exactly like apkUrl in release/version.json.
    applicationVariants.all {
        val variant = this
        outputs.all {
            if (variant.buildType.name == "release") {
                (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName = "v${variant.versionName}.apk"
            }
        }
    }

    lint {
        // Personal build: don't let lint warnings block or slow down assembleRelease.
        checkReleaseBuilds = false
        abortOnError = false
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures {
        buildConfig = true
    }
    androidResources {
        // Artwork is already WebP-compressed; don't waste time recompressing.
        noCompress += listOf("webp")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("com.github.Swordfish90:LibretroDroid:0.14.0") // same version Lemuroid 1.17 uses
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
}
