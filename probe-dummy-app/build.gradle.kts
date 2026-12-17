plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.emusetup.probedummy"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.emusetup.probedummy"
        minSdk = 33
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("sigA") {
            storeFile = file("keystores/probe_key_a.jks")
            storePassword = "emusetup_probe_a"
            keyAlias = "probe_a"
            keyPassword = "emusetup_probe_a"
        }
        create("sigB") {
            storeFile = file("keystores/probe_key_b.jks")
            storePassword = "emusetup_probe_b"
            keyAlias = "probe_b"
            keyPassword = "emusetup_probe_b"
        }
    }

    flavorDimensions += "probe"
    productFlavors {
        create("v1SameSig") {
            dimension = "probe"
            versionCode = 1
            versionName = "1.0.0"
            signingConfig = signingConfigs.getByName("sigA")
        }
        create("v2SameSig") {
            dimension = "probe"
            versionCode = 2
            versionName = "2.0.0"
            signingConfig = signingConfigs.getByName("sigA")
        }
        create("v2DiffSig") {
            dimension = "probe"
            versionCode = 2
            versionName = "2.0.0-diffsig"
            signingConfig = signingConfigs.getByName("sigB")
        }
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

    kotlinOptions {
        jvmTarget = "17"
    }
}
