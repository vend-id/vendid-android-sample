import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Your VendID API key (vend-id.com/sdk → "Get your key"): local.properties `vendidApiKey=vid_…`, or the environment
// variable VENDID_API_KEY. Never commit it.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val vendidApiKey: String = localProps.getProperty("vendidApiKey") ?: System.getenv("VENDID_API_KEY") ?: ""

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
    implementation("com.vendid:passport-sdk:0.1.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
}

// The face model: OpenCV SFace (Apache 2.0), 38.7 MB — downloaded once into the app's assets, checksum-pinned.
// The SDK reads it from assets/sface/ (it is not inside the SDK so apps that skip the face step stay small).
val sfaceFile = file("src/main/assets/sface/face_recognition_sface_2021dec.onnx")
val sfaceSha256 = "0ba9fbfa01b5270c96627c4ef784da859931e02f04419c829e83484087c34e79"
val sfaceUrl = "https://github.com/opencv/opencv_zoo/raw/main/models/face_recognition_sface/face_recognition_sface_2021dec.onnx"

fun sha256(f: File): String =
    MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

val downloadFaceModel by tasks.registering {
    outputs.file(sfaceFile)
    doLast {
        if (sfaceFile.isFile && sha256(sfaceFile) == sfaceSha256) return@doLast
        sfaceFile.parentFile.mkdirs()
        URI(sfaceUrl).toURL().openStream().use { input -> sfaceFile.outputStream().use { input.copyTo(it) } }
        val got = sha256(sfaceFile)
        if (got != sfaceSha256) {
            sfaceFile.delete()
            throw GradleException("SFace checksum mismatch: got $got, want $sfaceSha256")
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadFaceModel) }
