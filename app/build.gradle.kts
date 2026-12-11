import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Your VendID API key (vend-id.com/sdk → "Get your key"), required: local.properties `vendid.apiKey=vid_…` (wins), or the
// environment variable VENDID_API_KEY. local.properties is git-ignored: never commit the key.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val vendidApiKey: String = localProps.getProperty("vendid.apiKey")?.takeIf { it.isNotBlank() }
    ?: System.getenv("VENDID_API_KEY") ?: ""
// Only to test against a model host of your own (`<base>/sha256/<hex>`); empty: VendID's.
val vendidModelBase: String = localProps.getProperty("vendidModelBase") ?: System.getenv("VENDID_MODEL_BASE") ?: ""

android {
    namespace = "com.example.passportcheck"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.passportcheck"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "VENDID_API_KEY", "\"$vendidApiKey\"")
        buildConfigField("String", "VENDID_MODEL_BASE", "\"$vendidModelBase\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        resources.excludes += setOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation("com.vendid:passport-sdk:0.3.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
}

