plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

android {
    namespace = "com.emusetup.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.emusetup.app"
        minSdk = 33
        targetSdk = 34
        versionCode = 5
        versionName = "0.5.0-phase4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

val bundleProbeDummyApks = tasks.register<Copy>("bundleProbeDummyApks") {
    group = "phase0"
    description = "Compila los APKs de prueba de PackageInstaller (v1, v2 misma firma, v2 firma distinta) y los copia a assets/probe."
    dependsOn(
        ":probe-dummy-app:assembleV1SameSigRelease",
        ":probe-dummy-app:assembleV2SameSigRelease",
        ":probe-dummy-app:assembleV2DiffSigRelease"
    )

    val dummyOut = project(":probe-dummy-app").layout.buildDirectory.dir("outputs/apk")
    from(dummyOut.map { it.file("v1SameSig/release/probe-dummy-app-v1SameSig-release.apk") }) {
        rename { "probe-dummy-v1.apk" }
    }
    from(dummyOut.map { it.file("v2SameSig/release/probe-dummy-app-v2SameSig-release.apk") }) {
        rename { "probe-dummy-v2-same-sig.apk" }
    }
    from(dummyOut.map { it.file("v2DiffSig/release/probe-dummy-app-v2DiffSig-release.apk") }) {
        rename { "probe-dummy-v2-diff-sig.apk" }
    }
    into(layout.projectDirectory.dir("src/main/assets/probe"))
}

tasks.named("preBuild") {
    dependsOn(bundleProbeDummyApks)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Hilt + WorkManager
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Networking & Crypto (Ed25519)
    implementation(libs.okhttp)
    implementation(libs.tink.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
