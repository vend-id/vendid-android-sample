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
        // A local copy of the SDK (VendID's staging build), when VENDID_LOCAL_MAVEN points at one.
        System.getenv("VENDID_LOCAL_MAVEN")?.let { maven { url = uri(it) } }
    }
}

rootProject.name = "vendid-android-sample"
include(":app")
