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
        // VendID Passport SDK (com.vendid:passport-sdk). Public, no token needed.
        maven { url = uri("https://vend-id.github.io/maven") }
    }
}

rootProject.name = "vendid-android-sample"
include(":app")
