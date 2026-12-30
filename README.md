# VendID Passport SDK — Android sample

A complete passport and ID-card check in your Android app, in one call. The SDK brings its own screens (how-to video,
voice in 21 languages, code strip, chip, face with head turn) and hands back the verdicts: code strip read, chip read,
the issuing state's signature, face match, liveness, 18+.

## Run it in 5 minutes

You need Android Studio (or JDK 17 + the Android SDK) and an Android 10+ phone with NFC.

1. Get a key (free for development): https://vend-id.com/sdk → „Start free".
2. Put it in `local.properties` in the project root (git-ignored), or export `VENDID_API_KEY`:

   ```properties
   vendid.apiKey=vid_your_key_here
   ```

   A key in an app can be extracted. If your company uses checks by link, its keys read all its results: keep them on
   your server, never in an app ([docs/setup-key.md](docs/setup-key.md#which-key-may-go-into-an-app)).

3. `./gradlew installDebug`, open „Passport check", tap „Check a passport".

The first start downloads the on-device models once (about 114 MB). Details: [docs/setup-key.md](docs/setup-key.md).

## Use it in your own app

```kotlin
// settings.gradle.kts → dependencyResolutionManagement.repositories
maven { url = uri("https://vend-id.github.io/maven") }

// app/build.gradle.kts
implementation("com.vendid:passport-sdk:0.3.4")
```

```kotlin
private val verify = registerForActivityResult(VendIdVerify.Contract()) { result ->
    when (result) {
        is VendIdVerify.Result.Verified -> …     // identity passed; for 18+ also check result.verdicts.adult
        is VendIdVerify.Result.NotVerified -> …  // result.verdicts: which check did not pass
        VendIdVerify.Result.Cancelled -> …
        is VendIdVerify.Result.Failed -> …       // result.reason, e.g. VendIdVerify.MISSING_API_KEY
    }
}

verify.launch(VendIdVerify.Request(apiKey = BuildConfig.VENDID_API_KEY))
```

[`MainActivity.kt`](app/src/main/java/com/example/passportcheck/MainActivity.kt) is meant to be copied. Building with
an AI agent? Point it at [AGENTS.md](AGENTS.md).

## Docs

- [docs/results.md](docs/results.md): every result, verdict and error code, and what to do with it
- [docs/setup-key.md](docs/setup-key.md): the API key
- [docs/privacy.md](docs/privacy.md): what stays on the phone, what is counted

## No app of your own? Send a link

Create a verification with the API and send the person `https://vend-id.com/v/<token>` (mail, SMS or QR); the VendID
app does the check and your server gets a signed result by webhook. See https://vend-id.com/sdk.

## Questions

https://vend-id.com/sdk — an engineer answers within 4 hours on working days.

Licence of this sample: MIT. The face model: OpenCV SFace, Apache 2.0.
