plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}

val detektCli: Configuration by configurations.creating

dependencies {
    detektCli(libs.detekt.cli)
}

/** Static analysis for every module. The command line tool is used because it does not depend on the Android plugin's version. */
tasks.register<JavaExec>("detekt") {
    group = "verification"
    description = "Runs detekt on all Kotlin sources"
    classpath = detektCli
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    val report = layout.buildDirectory.file("reports/detekt.txt")
    args("--input", rootDir.path, "--excludes", "**/build/**,**/*.kts", "--config", file("config/detekt.yml").path, "--build-upon-default-config", "--report", "txt:${report.get().asFile.path}")
}
