plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":core:policy"))
    api(project(":core:design"))
    testImplementation(libs.junit)
}

// A test puts the script for the Google Sheet together, with the page for the computer inside. ci/desk/check.js works with it.
tasks.test {
    inputs.file("../../hub/data/src/main/assets/desk.html")
    outputs.dir(layout.buildDirectory.dir("desk"))
}
