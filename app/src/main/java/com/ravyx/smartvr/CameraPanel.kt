package com.ravyx.smartvr

import android.graphics.Paint
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max

@Composable
fun CameraPanel(
    modifier: Modifier = Modifier,
    vrMode: Boolean = false,
    settings: DetectionSettings = DetectionSettings(),
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val includePreviewFrame = remember { AtomicBoolean(vrMode) }
    val settingsReference = remember { AtomicReference(settings) }
    SideEffect {
        includePreviewFrame.set(vrMode)
        settingsReference.set(settings)
    }

    val previewView = remember(context) {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var detectorError by remember { mutableStateOf<String?>(null) }
    var detections by remember { mutableStateOf(emptyList<Detection>()) }
    var frameWidth by remember { mutableIntStateOf(0) }
    var frameHeight by remember { mutableIntStateOf(0) }
    var previewFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    DisposableEffect(owner, previewView) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var analyzer: CameraFrameAnalyzer? = null
        providerFuture.addListener({
            runCatching {
                val cameraProvider = providerFuture.get()
                provider = cameraProvider
                val preview = Preview.Builder()
                    .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                    .build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                    .build()
                val frameAnalyzer = CameraFrameAnalyzer(
                    context = context,
                    settingsProvider = { settingsReference.get() },
                    includePreviewFrame = { includePreviewFrame.get() },
                    onResult = { currentDetections, width, height, currentPreviewFrame ->
                        mainExecutor.execute {
                            detections = currentDetections
                            frameWidth = width
                            frameHeight = height
                            if (currentPreviewFrame != null) previewFrame = currentPreviewFrame
                            detectorError = null
                        }
                    },
                    onError = { message -> mainExecutor.execute { detectorError = message } },
                )
                analyzer = frameAnalyzer
                imageAnalysis.setAnalyzer(analysisExecutor, frameAnalyzer)
                cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                cameraError = null
                cameraReady = true
            }.onFailure { error ->
                cameraReady = false
                cameraError = error.message?.let { "Camera could not start: $it" }
                    ?: "Camera could not start. Check camera access and try again."
            }
        }, mainExecutor)

        onDispose {
            provider?.unbindAll()
            analysisExecutor.execute { analyzer?.close() }
            analysisExecutor.shutdown()
        }
    }

    val status = when {
        cameraError != null -> cameraError!!
        detectorError != null -> detectorError!!
        vrMode && previewFrame == null -> "Preparing VR view…"
        frameWidth == 0 -> "Loading offline ${settings.model.displayName} model…"
        detections.isEmpty() -> "Scanning offline · minimum ${(settings.threshold * 100).toInt()}%"
        else -> "Detected ${detections.size} object${if (detections.size == 1) "" else "s"} · on device"
    }

    Box(modifier.clip(RoundedCornerShape(if (vrMode) 0.dp else 24.dp)).background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize().alpha(if (vrMode) 0f else 1f),
            factory = { previewView },
        )

        if (vrMode) {
            Row(Modifier.fillMaxSize().background(Color.Black), verticalAlignment = Alignment.CenterVertically) {
                StereoEye(
                    frame = previewFrame,
                    detections = detections,
                    frameWidth = frameWidth,
                    frameHeight = frameHeight,
                    status = status,
                    hasError = cameraError != null || detectorError != null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                Spacer(Modifier.width(8.dp))
                StereoEye(
                    frame = previewFrame,
                    detections = detections,
                    frameWidth = frameWidth,
                    frameHeight = frameHeight,
                    status = status,
                    hasError = cameraError != null || detectorError != null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else if (frameWidth > 0 && frameHeight > 0) {
            DetectionOverlay(
                detections = detections,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (!vrMode) {
            AssistChip(
                onClick = {},
                label = { Text(if (cameraReady) "CAMERA READY" else "STARTING CAMERA") },
                modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
            )
            Text(
                text = status,
                modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp)
                    .background(Color(0xDD0A1422), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                color = if (cameraError != null || detectorError != null) Color(0xFFFFB4AB) else Color.White,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StereoEye(
    frame: android.graphics.Bitmap?,
    detections: List<Detection>,
    frameWidth: Int,
    frameHeight: Int,
    status: String,
    hasError: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(RoundedCornerShape(0.dp)).background(Color(0xFF122034))) {
        if (frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            DetectionOverlay(
                detections = detections,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = status,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
                .background(Color(0xDD0A1422), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            color = if (hasError) Color(0xFFFFB4AB) else Color.White,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
        )
    }
}

@Composable
private fun DetectionOverlay(
    detections: List<Detection>,
    frameWidth: Int,
    frameHeight: Int,
    modifier: Modifier = Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelTextSize = with(density) { 13.sp.toPx() }
    Canvas(modifier) {
        if (frameWidth <= 0 || frameHeight <= 0) return@Canvas
        val scale = max(size.width / frameWidth, size.height / frameHeight)
        val renderedWidth = frameWidth * scale
        val renderedHeight = frameHeight * scale
        val offsetX = (size.width - renderedWidth) / 2f
        val offsetY = (size.height - renderedHeight) / 2f

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(103, 237, 250)
                style = Paint.Style.STROKE
                strokeWidth = with(density) { 2.dp.toPx() }
            }
            val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(10, 20, 34)
                style = Paint.Style.FILL
            }
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = labelTextSize
                style = Paint.Style.FILL
            }
            detections.forEach { detection ->
                val left = offsetX + detection.left * renderedWidth
                val top = offsetY + detection.top * renderedHeight
                val right = offsetX + detection.right * renderedWidth
                val bottom = offsetY + detection.bottom * renderedHeight
                native.drawRect(left, top, right, bottom, boxPaint)
                val label = "${detection.label} ${(detection.confidence * 100).toInt()}%"
                val labelTop = (top - labelTextSize - with(density) { 8.dp.toPx() }).coerceAtLeast(0f)
                val padding = with(density) { 5.dp.toPx() }
                val labelBottom = labelTop + labelTextSize + padding * 2
                val labelWidth = labelPaint.measureText(label) + padding * 2
                val labelLeft = left.coerceIn(0f, (size.width - labelWidth).coerceAtLeast(0f))
                native.drawRoundRect(
                    labelLeft,
                    labelTop,
                    labelLeft + labelWidth,
                    labelBottom,
                    with(density) { 4.dp.toPx() },
                    with(density) { 4.dp.toPx() },
                    backgroundPaint,
                )
                native.drawText(label, labelLeft + padding, labelTop + labelTextSize + padding / 2f, labelPaint)
            }
        }
    }
}
