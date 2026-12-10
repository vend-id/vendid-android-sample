package com.example.passportcheck

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.vendid.passport.chip.PhoneChip
import com.vendid.passport.chip.SignatureVerdict
import com.vendid.passport.chip.signatureVerdict
import com.vendid.passport.face.FaceCheck
import com.vendid.passport.face.hasFace
import com.vendid.passport.liveness.HeadTurnLiveness
import com.vendid.passport.liveness.LivenessResult
import com.vendid.passport.mrz.ChipKey
import com.vendid.passport.mrz.MrzApi
import com.vendid.passport.mrz.MrzInfo
import com.vendid.passport.mrz.MrzRead
import com.vendid.passport.mrz.chipKeyFromMrz
import com.vendid.passport.mrz.maskDocNumber
import com.vendid.passport.mrz.mrzInfoFromMrz
import com.vendid.passport.nfc.BacResult
import com.vendid.passport.nfc.Dg2FaceDecoder
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A passport check in three steps, with the VendID Passport SDK:
 *
 * 1. Code strip: the back camera reads the MRZ through the VendID MRZ API (your key).
 * 2. Chip: the passport on the back of the phone; the SDK reads it over NFC with the key from the code strip and checks
 *    the issuing state's signature (Passive Authentication).
 * 3. Face: the front camera; the person turns the head to one side and back (liveness), the face is matched against the
 *    chip photo (SFace).
 */
class MainActivity : ComponentActivity() {

    private val http = OkHttpClient()
    private val mrzApi by lazy { MrzApi(http, apiKey = BuildConfig.VENDID_API_KEY) }
    private val chip by lazy { PhoneChip(assets) }
    private val face by lazy { FaceCheck(this) }
    private val io = Executors.newSingleThreadExecutor()

    private var screen by mutableStateOf<Screen>(Screen.Start)
    private val mrzBusy = AtomicBoolean(false)
    private val faceBusy = AtomicBoolean(false)
    @Volatile private var liveness: HeadTurnLiveness? = null
    @Volatile private var chipResult: BacResult? = null

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        screen = if (granted) Screen.Mrz() else Screen.Problem("The camera is needed to read the passport.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Content(screen) } }
    }

    // The SDK holds the NFC reader while the app is in front, so the passport never opens another app.
    override fun onResume() {
        super.onResume()
        chip.enable(this)
    }

    override fun onPause() {
        chip.disable(this)
        super.onPause()
    }

    override fun onDestroy() {
        face.close()
        face.closeDetector()
        io.shutdown()
        super.onDestroy()
    }

    // ── 0. Start ─────────────────────────────────────────────────────────────

    private fun start() {
        if (BuildConfig.VENDID_API_KEY.isBlank()) {
            screen = Screen.Problem("No API key. Put vendidApiKey=vid_… into local.properties and build again.")
            return
        }
        io.execute { face.prepareModel() } // copies the face model out of the assets once
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) screen = Screen.Mrz() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    // ── 1. Code strip ────────────────────────────────────────────────────────

    /** Back camera frame. One read in flight at a time; only the code-strip band is sent. */
    private fun onMrzFrame(frame: Bitmap) {
        if (screen !is Screen.Mrz || !mrzBusy.compareAndSet(false, true)) return
        val jpeg = Frames.jpeg(Frames.mrzBand(frame))
        io.execute {
            try {
                onMrzRead(mrzApi.read(jpeg))
            } finally {
                Thread.sleep(500) // at most two reads a second
                mrzBusy.set(false)
            }
        }
    }

    private fun onMrzRead(read: MrzRead) {
        when (read) {
            is MrzRead.Ok -> onCodeStrip(read.lines)
            MrzRead.NotYet -> Unit // no code strip in this frame yet: the next frame is sent
            is MrzRead.Failed -> screen = Screen.Problem("MRZ API: ${read.reason}. Check the key and the connection.")
        }
    }

    private fun onCodeStrip(lines: List<String>) {
        val key = chipKeyFromMrz(lines) ?: return
        val info = mrzInfoFromMrz(lines) ?: return
        screen = Screen.Chip(info)
        runOnUiThread { readChip(key, info) }
    }

    // ── 2. Chip ──────────────────────────────────────────────────────────────

    private fun readChip(key: ChipKey, info: MrzInfo) {
        chip.arm(
            key,
            onStart = { screen = Screen.Chip(info, "Reading the chip … hold still.") },
            onProgress = { bytes -> screen = Screen.Chip(info, "Reading the photo … ${bytes / 1024} KB") },
            onResult = { result -> onChipRead(info, result) },
            onError = { e -> screen = Screen.Problem("Chip read failed: ${e.message}") },
        )
    }

    /** Called on the NFC thread: blocking calls are fine here. */
    private fun onChipRead(info: MrzInfo, result: BacResult) {
        when {
            result.ok -> toFace(info, result)
            result.wrongKey -> { chip.disarm(); screen = Screen.Mrz("The chip refused the key. Scan the code strip again.") }
            else -> screen = Screen.Chip(info, "Lift the passport and place it flat on the back of the phone again.")
        }
    }

    private fun toFace(info: MrzInfo, result: BacResult) {
        chip.disarm()
        val photo = result.faceBytes?.let { Dg2FaceDecoder.decode(it) }
            ?: return run { screen = Screen.Problem("The chip photo could not be read.") }
        if (!runBlocking { face.arm(photo) }) return run { screen = Screen.Problem("No face on the chip photo.") }
        chipResult = result
        val challenge = HeadTurnLiveness(HeadTurnLiveness.randomSide())
        liveness = challenge
        screen = Screen.Face(info, photo, challenge.side, challenge.phase)
    }

    // ── 3. Face and liveness ─────────────────────────────────────────────────

    /** Front camera frame: face presence and head yaw on every frame, the face match on centre frames. */
    private fun onFaceFrame(frame: Bitmap, capturedAtNs: Long) {
        val challenge = liveness ?: return
        val current = screen as? Screen.Face ?: return
        val signal = runBlocking { face.detect(frame) }
        challenge.onSample(capturedAtNs / 1_000_000, signal.hasFace, signal.headYawDeg)
        if (challenge.wantsScore()) scoreCentreFrame(challenge, frame)
        challenge.result?.let { return finish(current, it) }
        screen = current.copy(phase = challenge.phase, wrongSide = challenge.wrongSide)
    }

    private fun scoreCentreFrame(challenge: HeadTurnLiveness, frame: Bitmap) {
        if (!faceBusy.compareAndSet(false, true)) return
        val phase = challenge.phase
        io.execute {
            try {
                val similarity = runBlocking { face.similarity(frame) } ?: return@execute
                if (challenge.phase == phase) challenge.onScore(similarity)
            } finally {
                faceBusy.set(false)
            }
        }
    }

    private fun finish(current: Screen.Face, result: LivenessResult) {
        liveness = null
        face.close()
        val signature = signatureVerdict(chipResult?.passiveAuth)
        screen = Screen.Result(current.info, current.photo, signature, result)
    }

    // ── UI ───────────────────────────────────────────────────────────────────

    @Composable
    private fun Content(s: Screen) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (s) {
                Screen.Start -> StartScreen()
                is Screen.Mrz -> MrzScreen(s)
                is Screen.Chip -> ChipScreen(s)
                is Screen.Face -> FaceScreen(s)
                is Screen.Result -> ResultScreen(s)
                is Screen.Problem -> ProblemScreen(s)
            }
        }
    }

    @Composable
    private fun StartScreen() {
        Text("Passport check", style = MaterialTheme.typography.headlineMedium)
        Text("Code strip → chip → face. Have your passport ready.")
        Button(onClick = ::start) { Text("Start") }
    }

    @Composable
    private fun MrzScreen(s: Screen.Mrz) {
        Text("Hold the photo page of your passport to the camera.", style = MaterialTheme.typography.titleMedium)
        s.hint?.let { Text(it) }
        CameraPreview(front = false) { frame, _ -> onMrzFrame(frame) }
    }

    @Composable
    private fun ChipScreen(s: Screen.Chip) {
        Text("Now hold the passport flat against the back of your phone.", style = MaterialTheme.typography.titleMedium)
        Text("${s.info.name} · ${maskDocNumber(s.info.docNumber)}")
        s.status?.let { Text(it) }
    }

    @Composable
    private fun FaceScreen(s: Screen.Face) {
        Text(livenessPrompt(s), style = MaterialTheme.typography.titleMedium)
        CameraPreview(front = true, onFrame = ::onFaceFrame)
    }

    @Composable
    private fun ResultScreen(s: Screen.Result) {
        Text("Result", style = MaterialTheme.typography.headlineMedium)
        Image(s.photo.asImageBitmap(), contentDescription = "Chip photo", Modifier.size(120.dp))
        Text("${s.info.name}, born ${s.info.birthDate}, ${s.info.nationality}")
        Text("Document ${maskDocNumber(s.info.docNumber)}, valid until ${s.info.expiry}")
        Text("State signature: ${signatureText(s.signature)}")
        Text("Face matches the chip photo: ${if (s.face.faceMatched) "yes" else "no"} (score %.2f)".format(s.face.faceScore))
        Text("Liveness: ${s.face.liveness.wire}")
        Button(onClick = { screen = Screen.Start }) { Text("Again") }
    }

    @Composable
    private fun ProblemScreen(s: Screen.Problem) {
        Text(s.message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = { screen = Screen.Start }) { Text("Back") }
    }
}

private fun livenessPrompt(s: Screen.Face): String = when {
    s.wrongSide && s.phase == HeadTurnLiveness.Phase.TURN -> "Other side, please."
    s.phase == HeadTurnLiveness.Phase.CENTRE_BEFORE -> "Look into the camera."
    s.phase == HeadTurnLiveness.Phase.TURN -> "Turn your head slowly to the ${s.side.name.lowercase()}."
    s.phase == HeadTurnLiveness.Phase.BACK_TO_CENTRE -> "And back to the camera."
    else -> "Hold still …"
}

private fun signatureText(v: SignatureVerdict): String = when (v) {
    SignatureVerdict.VALID -> "valid ✓"
    SignatureVerdict.INVALID -> "INVALID ✗"
    SignatureVerdict.UNKNOWN -> "could not be checked (issuer unknown)"
}

/** What the screen shows. */
sealed interface Screen {
    data object Start : Screen
    data class Mrz(val hint: String? = null) : Screen
    data class Chip(val info: MrzInfo, val status: String? = null) : Screen
    data class Face(
        val info: MrzInfo,
        val photo: Bitmap,
        val side: HeadTurnLiveness.Side,
        val phase: HeadTurnLiveness.Phase,
        val wrongSide: Boolean = false,
    ) : Screen
    data class Result(val info: MrzInfo, val photo: Bitmap, val signature: SignatureVerdict, val face: LivenessResult) : Screen
    data class Problem(val message: String) : Screen
}
