plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val buildNumber: Int = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// The release key comes from CI secrets and is never stored in the project.
val releaseKey: String? = System.getenv("KEYSTORE_FILE")
// Without one, a shared test key keeps updates installable. It is not secret and must not be used for a store.
val testKey: File = file("../../vii-sem-prep-android/app/debug.keystore")

android {
    namespace = "app.printnest"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.notmymeritbutbygrace.printnest"
        minSdk {
            version = release(26)
        }
        targetSdk {
            version = release(36)
        }
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Reading scans needs machine code for each kind of processor. Phones have the first two, the test phones the third.
        ndk {
            abiFilters += setOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    // Two apps from one source: PrintNest, and PrintNest Hub with the desk of an insurance agent around it. They can be on one phone together.
    flavorDimensions += "edition"
    productFlavors {
        create("nest") {
            dimension = "edition"
            isDefault = true
        }
        create("hub") {
            dimension = "edition"
            applicationIdSuffix = ".hub"
        }
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = file(releaseKey)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
                enableV2Signing = true
                enableV3Signing = true
            }
        }
        if (testKey.exists()) {
            getByName("debug") {
                storeFile = testKey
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
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        checkDependencies = true
        abortOnError = true
        // Newer library versions appear all the time, and that must not break a build that worked yesterday.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }

    packaging {
        jniLibs {
            // Packed, the app is half as large to download and to send on.
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/*.version", "META-INF/versions/9/OSGI-INF/**")
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":render"))
    implementation(project(":print:service"))
    implementation(project(":core:parts"))
    implementation(project(":core:camera"))
    implementation(project(":feature:home"))
    implementation(project(":feature:preview"))
    implementation(project(":feature:printers"))
    implementation(project(":feature:scan"))
    implementation(project(":feature:cover"))
    implementation(project(":feature:design"))
    implementation(project(":feature:viewer"))
    implementation(project(":feature:web"))
    implementation(project(":feature:photos"))
    implementation(project(":feature:templates"))
    implementation(project(":feature:history"))
    implementation(project(":feature:tools"))
    implementation(project(":feature:widgets"))
    implementation(project(":feature:campus"))
    implementation(project(":feature:settings"))
    "hubImplementation"(project(":hub:data"))
    "hubImplementation"(project(":feature:hub"))
    "hubImplementation"(project(":core:hub"))
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.splash)
    implementation(libs.androidx.navigation)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.hilt.navigation)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.rules)
    androidTestImplementation(libs.test.ext)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(libs.espresso)
    androidTestImplementation(libs.hilt.android)
    androidTestImplementation(libs.coroutines.android)
    androidTestImplementation(libs.room.runtime)
    androidTestImplementation(libs.pdfbox)
    androidTestImplementation(project(":print:raster"))
    androidTestImplementation(libs.androidx.lifecycle.viewmodel)
    debugImplementation(libs.compose.ui.test.manifest)
}
