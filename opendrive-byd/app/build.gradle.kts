plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.opendrive.byd"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.opendrive.byd"
        minSdk = 26
        // Android 10 target: fewer permissions for the car's installer to object to,
        // and the app still runs on newer head units
        targetSdk = 29
        // CI numbers every build, so the in-app updater can tell a newer one apart
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.0.$build"
        // head units are ARM; leave out the PC (x86) copies of native code
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            // the test copy for the PC emulator (Android 9 test) only, never published
            if (System.getenv("OD_X86") != null) abiFilters += "x86_64"
        }
    }

    // One fixed key for every build, so each new APK installs as an update over the last one.
    // It only identifies this open-source app's builds; it is not secret.
    signingConfigs {
        create("opendrive") {
            storeFile = file("opendrive-byd.keystore")
            storePassword = "opendrive-byd"
            keyAlias = "opendrive"
            keyPassword = "opendrive-byd"
            // the old JAR signature too: some car head units only accept APKs that carry it
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    buildTypes {
        release {
            // the optimiser makes the screens start and scroll much faster; names are kept (see proguard-rules.pro)
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("opendrive")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // installed straight onto the car, never through Google Play, so Play's minimum target does not apply
    lint { disable += "ExpiredTargetSdkVersion" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
