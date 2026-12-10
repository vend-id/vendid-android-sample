package com.example.passportcheck

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

/** Camera preview plus a frame callback: every frame upright, with its capture time (ns). */
@Composable
fun CameraPreview(front: Boolean, onFrame: (Bitmap, Long) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val analyzerThread = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(front) {
        // 4:3 at about 1280×960: the code strip needs ~1,100 px of width to read 44 characters.
        val resolution = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
        val preview = Preview.Builder().setResolutionSelector(resolution).build()
            .also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolution)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        analysis.setAnalyzer(analyzerThread) { image ->
            try {
                onFrame(Frames.upright(image), image.imageInfo.timestamp)
            } finally {
                image.close()
            }
        }
        val camera = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            providerFuture.get().apply { unbindAll(); bindToLifecycle(lifecycle, camera, preview, analysis) }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            analysis.clearAnalyzer()
            if (providerFuture.isDone) providerFuture.get().unbind(preview, analysis)
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f))
}

object Frames {

    fun upright(image: ImageProxy): Bitmap {
        val raw = image.toBitmap()
        val degrees = image.imageInfo.rotationDegrees
        if (degrees == 0) return raw
        val rotate = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, rotate, true)
    }

    /**
     * The lower part of a passport-shaped box in the middle of the frame: where the code strip is when the photo page
     * fills the view. Sending only this band keeps the portrait off the network.
     */
    fun mrzBand(frame: Bitmap): Bitmap {
        val boxW = (frame.width * 0.92f).toInt()
        val boxH = (boxW / 1.42f).toInt().coerceAtMost(frame.height)
        val left = (frame.width - boxW) / 2
        val top = (frame.height - boxH) / 2
        val bandTop = top + (boxH * 0.62f).toInt()
        return Bitmap.createBitmap(frame, left, bandTop, boxW, top + boxH - bandTop)
    }

    fun jpeg(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
