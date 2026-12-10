# VendID Passport SDK — Android sample

A complete passport check in your own Android app, in about 200 lines of Kotlin:

1. **Code strip** — the back camera reads the machine-readable zone (MRZ) through the VendID MRZ API.
2. **Chip** — the passport on the back of the phone: the SDK reads the chip over NFC with the key from the code strip
   (BAC or PACE), takes the data and the photo, and checks the **issuing state's signature** (Passive Authentication,
   ICAO 9303).
3. **Face** — the front camera: the person turns the head to one side and back (**liveness**), and the face is matched
   against the **chip photo** (OpenCV SFace).

The result: name, birth date, document, and three verdicts — state signature, face match (with score), liveness.
Passports and ID cards with a chip (TD3 and TD1). Android 10+ with NFC.

## Run it

You need Android Studio (or JDK 17 + the Android SDK), an Android phone with NFC, and a passport.

**1. Get your API key** (free for development): https://vend-id.com/sdk → „Start free". It looks like `vid_…`.

**2. Clone and put the key in** `local.properties` (in the project root, never committed):

```properties
vendidApiKey=vid_your_key_here
```

**3. Build and install** (phone connected with USB debugging):

```bash
./gradlew installDebug
```

The first build downloads the face model (38.7 MB, checksum-checked) into `app/src/main/assets/sface/`.

**4. Run** „Passport check" on the phone: Start → hold the photo page to the camera → place the passport flat on the
back of the phone → look into the front camera and turn your head as asked.

## Use the SDK in your own app

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://vend-id.github.io/maven") }
    }
}

// app/build.gradle.kts
dependencies {
    implementation("com.vendid:passport-sdk:0.1.0")
}
```

Then copy the `downloadFaceModel` task from [`app/build.gradle.kts`](app/build.gradle.kts) (or put
`face_recognition_sface_2021dec.onnx` into `src/main/assets/sface/` yourself).

| Step | SDK class | |
|---|---|---|
| Code strip | `MrzApi(http, apiKey).read(jpeg)` → `MrzRead.Ok(lines)` | call off the main thread; send only the code-strip band ([`Frames.mrzBand`](app/src/main/java/com/example/passportcheck/Camera.kt)) |
| Chip key | `chipKeyFromMrz(lines)`, `mrzInfoFromMrz(lines)` | |
| Chip | `PhoneChip(assets)`: `enable(activity)` in `onResume`, `disable(activity)` in `onPause`, `arm(key, onStart, onProgress, onResult, onError)` → `BacResult` | callbacks arrive on the NFC thread |
| State signature | `signatureVerdict(result.passiveAuth)` → `VALID` / `INVALID` / `UNKNOWN` | the trust anchors (CSCA) ship inside the SDK |
| Chip photo | `Dg2FaceDecoder.decode(result.faceBytes)` | JPEG and JPEG 2000 |
| Face | `FaceCheck(context)`: `arm(chipPhoto)`, `detect(frame)`, `similarity(frame)` | threshold at a false-match rate of 0.1 % |
| Liveness | `HeadTurnLiveness(side)`: `onSample(…)`, `wantsScore()`, `onScore(…)`, `result` | 15 s; a printed photo or a still on a screen fails |

Everything in [`MainActivity.kt`](app/src/main/java/com/example/passportcheck/MainActivity.kt) is meant to be copied.

## What stays on the phone

The chip is read, its signature checked and the face matched **on the phone**. Only the code-strip band of the camera
frames goes to the MRZ API (EU server, read in memory and dropped). The chip data, the chip photo and the face never
leave the phone unless your app sends them.

Your API key is inside the APK, like any key in an app. Keep your key's monthly limit in mind, or put the MRZ call
behind your own server for production.

## No app of your own? Send a link

If you only need the answer, not an app: create a verification with the API, send the person the link
`https://vend-id.com/v/<token>` (mail, SMS or QR); the VendID app does the three steps and your server gets a **signed
result** (JWS) by webhook. See https://vend-id.com/sdk.

## Questions

https://vend-id.com/sdk — an engineer answers within 4 hours on working days.

Licence of this sample: MIT. The face model: OpenCV SFace, Apache 2.0.
