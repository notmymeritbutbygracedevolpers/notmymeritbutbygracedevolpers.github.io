pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PrintNest"

include(":core:model")
include(":print:ipp")
include(":print:raster")
include(":print:escpos")
include(":print:net")
include(":convert:office")
include(":scan:escl")
include(":core:data")
include(":core:ui")
include(":print:transport")
include(":print:discovery")
include(":render")
include(":print:service")
