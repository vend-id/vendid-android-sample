# AGENTS.md — put the VendID passport check into an Android app

Follow the steps in order. Copy the code exactly. Do not invent API: every name below exists in
`com.vendid:passport-sdk`. The working reference is this repo's `app/`.

## Goal

One call opens the SDK's own screens (start page, how-to video, voice, code strip, chip, face + head turn) and returns
one `VendIdVerify.Result` to your activity. Your app writes no camera, NFC or face code.

## Prerequisites

| Item | Value |
|---|---|
| `minSdk` | 29 (Android 10) or higher |
| `compileSdk` | 35 (this sample) |
| Kotlin, AndroidX | `androidx.activity` (`registerForActivityResult`) |
| Hardware for a full check | NFC (chip), a camera; a USB smart-card reader also works |
| Permissions | none to add: the SDK's manifest declares `CAMERA`, `NFC`, `VIBRATE`, `INTERNET`; features `nfc`, `camera`, `usb.host` all `required="false"`. The SDK asks for the camera itself |
| Network | first run downloads the on-device models once (~114 MB, SHA-256 pinned); the count event and the Cloud reader need internet |
| API key | `vid_…` from https://vend-id.com/sdk → „Start free". Required |

## 1. Dependency

`settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://vend-id.github.io/maven") }
    }
}
```

`app/build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.vendid:passport-sdk:0.3.4")
}
```

## 2. Key → BuildConfig (never in git)

`local.properties` (project root; already git-ignored — check `.gitignore` contains `local.properties`):

```properties
vendid.apiKey=vid_your_key_here
```

CI or shell instead: `export VENDID_API_KEY=vid_your_key_here`. `local.properties` wins.

`app/build.gradle.kts`, top of file and inside `android { defaultConfig { … } }`:

```kotlin
import java.util.Properties

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val vendidApiKey: String = localProps.getProperty("vendid.apiKey")?.takeIf { it.isNotBlank() }
    ?: System.getenv("VENDID_API_KEY") ?: ""

android {
    defaultConfig {
        buildConfigField("String", "VENDID_API_KEY", "\"$vendidApiKey\"")
    }
    buildFeatures { buildConfig = true }
}
```

A missing key must not crash the app: disable your start button while the key is blank and show
`"VendID API key missing. Set VENDID_API_KEY in local.properties or as an environment variable."`
(reference: `app/src/main/java/com/example/passportcheck/ApiKeySetup.kt`).

## 3. Launch

In a `ComponentActivity`, as a property (not inside `onCreate`):

```kotlin
private val verify = registerForActivityResult(VendIdVerify.Contract()) { result -> onResult(result) }
```

On your button:

```kotlin
verify.launch(
    VendIdVerify.Request(
        apiKey = BuildConfig.VENDID_API_KEY,                              // required, every reader
        reader = VendIdVerify.Choice(VendIdVerify.Reader.DEVICE_GPU),     // DEVICE_GPU | DEVICE_CPU | CLOUD
        camera = VendIdVerify.Choice(VendIdVerify.Camera.BACK),           // BACK | FRONT
        liveness = VendIdVerify.Choice(true),                             // head turn after the face match
        language = VendIdVerify.Choice(null),                             // null = phone language; else a tag of VendIdVerify.LANGUAGES
        showTimings = false,                                              // true: read times on screen (testing)
    ),
)
```

| Field | Type, default | Notes |
|---|---|---|
| `apiKey` | `String`, required | blank → `Result.Failed(VendIdVerify.MISSING_API_KEY)` at once, no screen opens |
| `reader` | `Choice<Reader>`, `DEVICE_GPU` | who reads the code strip: phone GPU, phone CPU, VendID cloud. GPU not available → the SDK says so and uses CPU. `Reader.DEVICE` is deprecated (= `DEVICE_GPU`) |
| `camera` | `Choice<Camera>`, `BACK` | camera for the code strip |
| `liveness` | `Choice<Boolean>`, `true` | `false`: no head turn, `verdicts.liveness == null` |
| `language` | `Choice<String?>`, `null` | tags: `en ar bg bs cs de es fr hr hu it lt lv nl pl pt sk sl sr-Cyrl tr uk`; another tag throws `IllegalArgumentException` when the `Request` is built |
| `showTimings` | `Boolean`, `false` | |
| `modelBase` | `String?`, `null` | only for your own model mirror (`<base>/sha256/<hex>`); leave null |
| `linkToken` | `String?`, `null` | a verification link's token (`https://vend-id.com/v/<token>`); leave null in your own flow |
| `analytics` | `Boolean`, `false` | VendID's own app only; leave false |

`Choice(default, userCanChange = true)`: with `userCanChange = false` the person does not see that switch.

Optional progress for your own UI (main thread, no personal data), set in `onCreate`, cleared in `onDestroy`:

```kotlin
VendIdVerify.setProgressListener { p ->
    when (p) {
        is VendIdVerify.Progress.ModelDownload -> { /* p.bytesRead, p.bytesTotal */ }
        is VendIdVerify.Progress.Chip -> { /* p.step: CONNECTING|READING_DATA|READING_PHOTO|CHECKING_SIGNATURE, p.percent, p.resumed */ }
    }
}
// onDestroy: VendIdVerify.setProgressListener(null)
```

## 4. Handle the result

```kotlin
private fun onResult(result: VendIdVerify.Result) = when (result) {
    is VendIdVerify.Result.Verified -> { /* identity checks passed; check result.verdicts.adult yourself for 18+ */ }
    is VendIdVerify.Result.NotVerified -> { /* finished, a check failed: read result.verdicts */ }
    VendIdVerify.Result.Cancelled -> { /* person left; offer to start again */ }
    is VendIdVerify.Result.Failed -> when {
        result.reason == VendIdVerify.MISSING_API_KEY -> { /* build without a key: show the key dialog */ }
        result.reason.startsWith("engine_error:") -> { /* SDK error: log it, offer to try again */ }
        else -> { /* link run could not finish: show result.reason */ }
    }
}
```

`Verified` / `NotVerified` carry `verdicts: VendIdVerify.Verdicts`:

| Field | Values | Meaning |
|---|---|---|
| `codeStripRead` | `Boolean` | the MRZ was read |
| `chipRead` | `Boolean` | the chip was read (false on a phone without NFC: code strip only) |
| `signature` | `VALID` `INVALID` `UNKNOWN` `NOT_READ` | issuing state's signature on the chip (Passive Authentication) |
| `face` | `MATCHED` `NO_MATCH` `NOT_CHECKED` | live face vs chip photo |
| `liveness` | `"passed"` `"failed"` `"timeout"` or `null` | head turn; `null` when switched off |
| `adult` | `true` `false` `null` | 18+ from the birth date; `null` when unknown |
| `reason` | `String?` | why the run did not finish; null when it did. A text for people (run's language) — show it, do not parse it |

`Verified` ⇔ `reason == null && codeStripRead && chipRead && signature == VALID && face != NO_MATCH &&
(liveness == null || liveness == "passed")`. **`Verified` is not an age verdict**: an app selling 18+ goods must also
require `verdicts.adult == true`.

Every code and the recommended reaction: `docs/results.md`.

The result arrives when the person taps „Done" on the SDK's last screen; Back on the SDK's start page gives `Cancelled`.

## Testing

Emulator (no NFC, no real passport, no real GPU):

| Works | Does not |
|---|---|
| build, launch, the SDK start page, language picker | the chip step (no NFC: the start page says so; a run ends code-strip-only) |
| missing-key path: blank key → dialog / `MISSING_API_KEY` | reading a real code strip from the virtual camera |
| Back on the start page → `Cancelled` | Phone · GPU: greyed on an emulator („not available on this phone"); Phone · CPU reads |
| Phone · CPU scan screen (camera frames are read) | |
| unit tests of your result handling (`./gradlew :app:testDebugUnitTest`) | |

Real phone checklist (Android 10+, NFC on):

1. `./gradlew installDebug`; open the app; the key field is filled; the start button is enabled.
2. First start: the start page downloads the models (one bar); Start is enabled when done.
3. Passport photo page / ID card back to the back camera → code strip read ✓.
4. Passport on the back of the phone (or on the USB reader) → chip bar to 100 %, signature checked.
5. Face + head turn left, right, centre.
6. „Done" → your app shows `Verified` and `adult`.
7. Lift the passport during the chip read → „Card lost", the read continues where it stopped.
8. Logcat `VendIdCount`: `scan count sent: 1 event(s), http 200`.

## Never in code

- The API key in source or git (only `local.properties` / env → `BuildConfig`).
- A key of a company that uses checks by link (`POST /v1/verifications`), anywhere in an app: a key in an APK can be
  extracted, and every key of such a company reads all its results. Ask the person you build for before you put a key in
  (`docs/setup-key.md`).
- Logging or storing names, document numbers, dates or the chip photo; the SDK hands none of them back.
- Parsing `verdicts.reason` or a link-run `Failed.reason` (texts for people).
- `analytics = true` (VendID's own app only).
- Treating `Verified` as „18+".

## Anonymous scan count

Every run (finished, failed, cancelled) sends one event under your key to `POST https://api.vend-id.com/v1/scans`,
on the SDK's own thread, never delaying your result. Offline: queued on the phone (max 500), sent later.

Sent: random run id, time, outcome, reader (`gpu`/`cpu`/`cloud`), step reached, result per step, signature verdict,
a reason code, timings, document type (`TD1`/`TD3`), chip transport (`phone`/`usb`), card-lost count, link run yes/no,
phone model, SDK version.

Never sent: name, document number, dates, issuing state or nationality, images, code-strip text, chip data, face score,
any text shown to the person. Details: `docs/privacy.md`.

## Links

- Get a key, pricing, support: https://vend-id.com/sdk
- Results reference: `docs/results.md` · Key setup: `docs/setup-key.md` · Privacy: `docs/privacy.md`
- Reference code: `app/src/main/java/com/example/passportcheck/MainActivity.kt`, `ApiKeySetup.kt`
