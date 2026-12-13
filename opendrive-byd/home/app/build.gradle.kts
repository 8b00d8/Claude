plugins { id("com.android.application") }

// "OpenDrive Home": the small add-on that lets the car's Home button open OpenDrive.
// It is separate so that the main app installs even on cars whose installer refuses home-screen apps.
val build = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "io.github.opendrive.byd.home"
    compileSdk = 34
    defaultConfig {
        applicationId = "io.github.opendrive.byd.home"
        minSdk = 21; targetSdk = 29
        versionCode = build; versionName = "1.0.$build"
    }
    signingConfigs {
        create("t") {
            storeFile = file("opendrive-byd.keystore"); storePassword = "opendrive-byd"
            keyAlias = "opendrive"; keyPassword = "opendrive-byd"
            enableV1Signing = true; enableV2Signing = true
        }
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("t") } }
    // installed straight onto the car, never through Google Play, so Play's minimum target does not apply
    lint { disable += "ExpiredTargetSdkVersion" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
