# VendID Passport SDK — Android sample

A complete passport check in your own Android app, in one call. The SDK brings its own screens — a how-to video,
the voice in the phone's language, the code strip, the chip, the face — and hands back the result:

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

**1. Set your API key** (required; free for development at https://vend-id.com/sdk → „Start free", it looks like `vid_…`):

```properties
# local.properties (project root, git-ignored)    — or: export VENDID_API_KEY=vid_your_key_here
vendid.apiKey=vid_your_key_here
```

**2.** `./gradlew installDebug` — **3.** open „Passport check" and tap „Check a passport". The key field is filled from
the build; without a key the app says how to set it and „Check a passport" stays off until one is typed in.

Every run is counted anonymously under your key (the SDK sends no name, number, dates, images or code-strip text).

**Build and install** (phone connected with USB debugging):

```bash
./gradlew installDebug
```

The code strip is read on the phone (GPU or CPU) or in VendID's cloud. On first use the SDK downloads its models once (about 114 MB, each checked against its pinned SHA-256) and shows the progress on its first screen.

Progress for your own UI (optional): `VendIdVerify.setProgressListener { p -> }` gets `Progress.ModelDownload(bytesRead, bytesTotal)` and `Progress.Chip(step, percent, resumed)` on the main thread, no personal data. If the passport moves during the chip read, the read continues where it stopped (`resumed = true`).

**Run** „Passport check" on the phone: „Check a passport" → the SDK's screens guide through the rest.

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
    implementation("com.vendid:passport-sdk:0.2.1")
}
```

```kotlin
val verify = registerForActivityResult(VendIdVerify.Contract()) { result ->
    when (result) {
        is VendIdVerify.Result.Verified -> …       // result.verdicts: code strip, chip, state signature, face, 18+
        is VendIdVerify.Result.NotVerified -> …    // the same verdicts, each on its own: which one did not pass
        VendIdVerify.Result.Cancelled -> …
        is VendIdVerify.Result.Failed -> …         // result.reason
    }
}
verify.launch(VendIdVerify.Request())   // on the phone, back camera, a USB reader when one is plugged in
```

No model setup: the SDK downloads its models on first use. `Request(apiKey = "vid_…")` is required; a blank key comes back as `Result.Failed(VendIdVerify.MISSING_API_KEY)`.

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
