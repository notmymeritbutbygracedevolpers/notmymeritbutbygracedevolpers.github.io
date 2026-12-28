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

include(":app")
include(":core:model")
include(":core:policy")
include(":core:design")
include(":core:hub")
include(":scan:epson")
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
include(":core:parts")
include(":core:camera")
include(":feature:home")
include(":feature:preview")
include(":feature:printers")
include(":feature:scan")
include(":feature:cover")
include(":feature:design")
include(":feature:viewer")
include(":feature:web")
include(":feature:photos")
include(":feature:templates")
include(":feature:history")
include(":feature:tools")
include(":feature:widgets")
include(":feature:campus")
include(":feature:settings")
include(":hub:data")
include(":feature:hub")
