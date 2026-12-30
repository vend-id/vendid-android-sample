# Set up the API key

1. Get a key at https://vend-id.com/sdk → „Start free" (free for development). It looks like `vid_` + 32 letters and digits.
2. Put it in `local.properties` in the project root:

   ```properties
   vendid.apiKey=vid_your_key_here
   ```

   Or set the environment variable (CI, shell): `export VENDID_API_KEY=vid_your_key_here`. If both are set,
   `local.properties` wins.
3. Build. `app/build.gradle.kts` copies the key into `BuildConfig.VENDID_API_KEY`; the app's key field is filled from it.

`local.properties` is in `.gitignore`: the key never goes into git. Do not put it in source files.

Without a key the app shows „VendID API key missing. Set VENDID_API_KEY in local.properties or as an environment
variable." and „Check a passport" stays off until a key is typed into the field. The SDK itself answers a blank key with
`Result.Failed(VendIdVerify.MISSING_API_KEY)` and opens no screen.

The key is required for every reader (phone GPU, phone CPU, cloud): each run is counted under it (`docs/privacy.md`),
and the cloud reader reads with it.

## Which key may go into an app

A key inside an APK can be extracted, like any key in an app. **Does your company use checks by link
(`POST /v1/verifications`)? Then never put one of its keys into an app.** Every key of such a company reads the results
of all the company's checks that we still hold, names and birth dates included, also a key you use for the SDK alone.
Keep those keys on your server and write to us before you publish an app with the SDK: hello@vend-id.com. A key of a
company without checks by link counts runs and reads code strips; there are no results it could open.

Was such a key in an app you gave out? Tell us at once, we block it and issue a new one.
