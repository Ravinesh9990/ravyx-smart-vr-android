package com.ravyx.smartvr

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.Executors
import kotlin.math.hypot

internal data class TrackedHand(val joints: List<PointF>, val pinchRatio: Float)

@Composable
internal fun TrackWorldHand(onFrame: (TrackedHand?) -> Unit, onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val resumed = owner.lifecycle.currentStateAsState().value == Lifecycle.State.RESUMED
    val latestFrame by rememberUpdatedState(onFrame)
    val latestStatus by rememberUpdatedState(onStatus)
    DisposableEffect(context, owner, resumed) {
        if (!resumed || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            latestFrame(null)
            latestStatus("Allow camera access for hand control. Drag to look around.")
            return@DisposableEffect onDispose {}
        }
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        var tracker: HandLandmarker? = null
        var active = true
        var failed = false
        var last = -100L
        latestStatus("Raise one hand in front of the rear camera")
        future.addListener({
            if (active) try {
                provider = future.get()
                analysis.setAnalyzer(worker) { frame ->
                    try {
                        val time = frame.imageInfo.timestamp / 1_000_000
                        if (failed || time - last < 66) return@setAnalyzer
                        last = time
                        val detector = tracker ?: HandLandmarker.createFromOptions(context,
                            HandLandmarker.HandLandmarkerOptions.builder()
                                .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
                                .setRunningMode(RunningMode.VIDEO).setNumHands(1).build()
                        ).also { tracker = it }
                        val source = frame.toBitmap()
                        val angle = frame.imageInfo.rotationDegrees
                        val upright = if (angle == 0) source else Bitmap.createBitmap(source, 0, 0, source.width, source.height,
                            Matrix().apply { postRotate(angle.toFloat()) }, true)
                        try {
                            val image = BitmapImageBuilder(upright).build()
                            val points = try { detector.detectForVideo(image, time).landmarks().firstOrNull()?.map { PointF(it.x(), it.y()) } }
                                finally { image.close() }
                            val hand = points?.takeIf { it.size == 21 }?.let {
                                fun distance(a: Int,b: Int) = hypot((it[a].x-it[b].x)*upright.width,(it[a].y-it[b].y)*upright.height)
                                TrackedHand(it, distance(4,8)/distance(5,17).coerceAtLeast(1f))
                            }
                            main.execute { if (active) latestFrame(hand) }
                        } finally {
                            if (source !== upright) upright.recycle()
                            source.recycle()
                        }
                    } catch (e: Exception) {
                        failed = true
                        main.execute { if (active) { latestFrame(null); latestStatus("Hand tracking unavailable. Re-enter the space to retry.") } }
                    } finally { frame.close() }
                }
                provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
            } catch (e: Exception) { latestStatus("Rear camera unavailable. Drag to look around.") }
        }, main)
        onDispose {
            active = false
            analysis.clearAnalyzer()
            provider?.unbind(analysis)
            worker.execute { tracker?.close() }
            worker.shutdown()
        }
    }
}
