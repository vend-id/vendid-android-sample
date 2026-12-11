package com.example.passportcheck

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vendid.passport.VendIdVerify

/**
 * The whole VendID passport check in one call: the SDK opens its own screens (how-to video, voice in the phone's
 * language, code strip, chip, face) and hands back the result, each verdict on its own.
 */
class MainActivity : ComponentActivity() {

    private var result by mutableStateOf<VendIdVerify.Result?>(null)

    private val verify = registerForActivityResult(VendIdVerify.Contract()) { r ->
        result = r
        ApiKeySetup.dialogFor(r)?.let { dialog = it }
    }

    /**
     * The VendID API key, required for every check: built in from `local.properties` (`vendid.apiKey`) or the
     * environment variable VENDID_API_KEY, or typed on this screen and kept on the device (plain app preferences — fine
     * for a sample; in your own app keep it on your server or in encrypted storage). Never logged.
     */
    private val prefs by lazy { getSharedPreferences("vendid", MODE_PRIVATE) }
    private var apiKey by mutableStateOf("")
    private var dialog by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Optional: the check's progress for your own UI or logs (main thread, no personal data). The SDK's screens
        // already show it; here it only goes to Logcat.
        VendIdVerify.setProgressListener { p ->
            when (p) {
                is VendIdVerify.Progress.ModelDownload -> Log.i(TAG, "models ${p.bytesRead / 1_000_000} of ${p.bytesTotal / 1_000_000} MB")
                is VendIdVerify.Progress.Chip -> Log.i(TAG, "chip ${p.step} ${p.percent} %" + if (p.resumed) " (continuing)" else "")
            }
        }
        apiKey = ApiKeySetup.initial(BuildConfig.VENDID_API_KEY, prefs.getString(KEY_API, null))
        if (!ApiKeySetup.canStart(apiKey)) dialog = ApiKeySetup.MISSING
        setContent {
            MaterialTheme {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("Passport check", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it.trim(); prefs.edit().putString(KEY_API, apiKey).apply() },
                        label = { Text("VendID API key") },
                        placeholder = { Text("vid_…") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = ApiKeySetup.canStart(apiKey),
                        onClick = { verify.launch(VendIdVerify.Request(apiKey = apiKey, modelBase = BuildConfig.VENDID_MODEL_BASE.ifEmpty { null },
                            // Phone · GPU first; Phone · CPU and Cloud stay on the start page. Timings shown (test build).
                            reader = VendIdVerify.Choice(VendIdVerify.Reader.DEVICE_GPU), showTimings = true)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Check a passport") }
                    result?.let { ResultText(it) }
                    dialog?.let { text ->
                        AlertDialog(
                            onDismissRequest = { dialog = null },
                            confirmButton = { TextButton(onClick = { dialog = null }) { Text("OK") } },
                            text = { Text(text) },
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        VendIdVerify.setProgressListener(null)
        super.onDestroy()
    }

    private companion object {
        const val TAG = "PassportCheck"
        const val KEY_API = "api_key"
    }
}

@androidx.compose.runtime.Composable
private fun ResultText(r: VendIdVerify.Result) {
    when (r) {
        is VendIdVerify.Result.Verified -> Verdicts("Verified ✓", r.verdicts)
        is VendIdVerify.Result.NotVerified -> Verdicts("Not verified", r.verdicts)
        VendIdVerify.Result.Cancelled -> Text("Cancelled")
        is VendIdVerify.Result.Failed -> Text("Could not finish: ${r.reason}")
    }
}

@androidx.compose.runtime.Composable
private fun Verdicts(title: String, v: VendIdVerify.Verdicts) {
    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text("Code strip read: ${v.codeStripRead}")
    Text("Chip read: ${v.chipRead} · state signature: ${v.signature}")
    Text("Face: ${v.face}" + (v.liveness?.let { " · liveness: $it" } ?: ""))
    Text("18+: ${v.adult ?: "unknown"}")
    v.reason?.let { Text("Why: $it") }
}
