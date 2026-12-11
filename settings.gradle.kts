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

rootProject.name = "android-b2b"

include(":app")
include(":core:model")
include(":core:network")
include(":core:auth")
include(":core:designsystem")
include(":feature:home")
include(":feature:flightsearch")
include(":feature:flightinfo")
include(":feature:booking")
include(":feature:payment")
include(":feature:ticket")
include(":feature:order")
include(":feature:customer")
include(":feature:finance")
include(":feature:paymentconfig")
include(":feature:accountadmin")
include(":feature:settings")
include(":feature:docs")
