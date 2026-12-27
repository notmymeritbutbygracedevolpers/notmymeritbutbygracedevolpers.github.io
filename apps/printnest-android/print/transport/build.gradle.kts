plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.printnest.print.transport"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk {
            version = release(26)
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":scan:epson"))
    implementation(libs.androidx.core)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
