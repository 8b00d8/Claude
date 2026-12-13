plugins { id("com.android.application") }

// Tiny test apps, each with one thing the full OpenDrive app has, to find what the car's installer refuses.
android {
    namespace = "io.github.opendrive.test"
    compileSdk = 34
    defaultConfig { minSdk = 21; targetSdk = 34; versionCode = 1; versionName = "1" }
    signingConfigs {
        create("t") {
            storeFile = file("opendrive-byd.keystore"); storePassword = "opendrive-byd"
            keyAlias = "opendrive"; keyPassword = "opendrive-byd"
            enableV1Signing = true; enableV2Signing = true
        }
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("t") } }
    flavorDimensions += "t"
    productFlavors {
        create("plain") { dimension = "t"; applicationIdSuffix = ".plain"; resValue("string", "name", "Test 1 Plain") }
        create("old") { dimension = "t"; applicationIdSuffix = ".old"; targetSdk = 28; resValue("string", "name", "Test 2 Older Android") }
        create("home") { dimension = "t"; applicationIdSuffix = ".home"; resValue("string", "name", "Test 3 Home screen") }
        create("byd") { dimension = "t"; applicationIdSuffix = ".byd"; resValue("string", "name", "Test 4 BYD permissions") }
        create("extras") { dimension = "t"; applicationIdSuffix = ".extras"; resValue("string", "name", "Test 5 Extras") }
    }
    // installed straight onto the car, never through Google Play, so Play's minimum target does not apply
    lint { disable += "ExpiredTargetSdkVersion" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
