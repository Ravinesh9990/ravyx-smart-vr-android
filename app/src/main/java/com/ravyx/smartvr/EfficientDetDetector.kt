package com.ravyx.smartvr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

enum class DetectorModel(
    val displayName: String,
    val description: String,
    val minimumFrameIntervalMillis: Long,
) {
    STANDARD("Standard", "EfficientDet Lite2 · 80 common categories", 100L),
    ADVANCED("Advanced", "Open Images V7 · 601 categories · slower", 300L),
}

data class DetectionSettings(
    val model: DetectorModel = DetectorModel.STANDARD,
    val threshold: Float = DEFAULT_THRESHOLD,
) {
    companion object {
        const val DEFAULT_THRESHOLD = 0.45f
        const val MIN_THRESHOLD = 0.20f
        const val MAX_THRESHOLD = 0.80f
    }
}

data class Detection(
    val label: String,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

private interface FrameDetector : Closeable {
    fun detect(bitmap: Bitmap, threshold: Float): List<Detection>
}

private class StandardObjectDetector(context: Context) : FrameDetector {
    private val detector = ObjectDetector.createFromOptions(
        context,
        ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(STANDARD_MODEL_ASSET).build())
            .setRunningMode(RunningMode.IMAGE)
            .setScoreThreshold(MODEL_FLOOR_THRESHOLD)
            .setMaxResults(MAX_DETECTIONS)
            .build(),
    )

    override fun detect(bitmap: Bitmap, threshold: Float): List<Detection> {
        return detector.detect(BitmapImageBuilder(bitmap).build()).detections().mapNotNull { detection ->
            val category = detection.categories().maxByOrNull { it.score() } ?: return@mapNotNull null
            if (category.score() < threshold) return@mapNotNull null
            val box = detection.boundingBox()
            if (bitmap.width <= 0 || bitmap.height <= 0 || box.width() <= 0 || box.height() <= 0) {
                return@mapNotNull null
            }
            Detection(
                label = category.categoryName().ifBlank { "Unknown object" },
                confidence = category.score().coerceIn(0f, 1f),
                left = (box.left.toFloat() / bitmap.width).coerceIn(0f, 1f),
                top = (box.top.toFloat() / bitmap.height).coerceIn(0f, 1f),
                right = (box.right.toFloat() / bitmap.width).coerceIn(0f, 1f),
                bottom = (box.bottom.toFloat() / bitmap.height).coerceIn(0f, 1f),
            )
        }
    }

    override fun close() {
        detector.close()
    }

    private companion object {
        const val STANDARD_MODEL_ASSET = "efficientdet_lite2.tflite"
        const val MODEL_FLOOR_THRESHOLD = 0.05f
        const val MAX_DETECTIONS = 30
    }
}

private class OpenImagesDetector(context: Context) : FrameDetector {
    private val environment = OrtEnvironment.getEnvironment()
    private val labels = context.assets.open(LABELS_ASSET).bufferedReader().use { reader ->
        org.json.JSONObject(reader.readText())
    }
    private val session: OrtSession

    init {
        val modelFile = context.cacheDir.resolve(MODEL_ASSET)
        if (!modelFile.exists() || modelFile.length() != MODEL_BYTES) {
            context.assets.open(MODEL_ASSET).use { input ->
                modelFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val options = OrtSession.SessionOptions()
        options.setIntraOpNumThreads(INFERENCE_THREADS)
        options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        session = try {
            environment.createSession(modelFile.absolutePath, options)
        } finally {
            options.close()
        }
    }

    override fun detect(bitmap: Bitmap, threshold: Float): List<Detection> {
        require(bitmap.width > 0 && bitmap.height > 0) { "Camera returned an empty frame." }
        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        try {
            val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
            resized.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            val inputValues = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
            val planeSize = INPUT_SIZE * INPUT_SIZE
            for (index in pixels.indices) {
                val pixel = pixels[index]
                inputValues[index] = ((pixel shr 16) and 0xFF) / 255f
                inputValues[planeSize + index] = ((pixel shr 8) and 0xFF) / 255f
                inputValues[2 * planeSize + index] = (pixel and 0xFF) / 255f
            }

            OnnxTensor.createTensor(
                environment,
                FloatBuffer.wrap(inputValues),
                longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
            ).use { input ->
                session.run(mapOf(INPUT_NAME to input)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    val boxes = result.get(BOXES_OUTPUT).get().value as Array<Array<FloatArray>>
                    @Suppress("UNCHECKED_CAST")
                    val scores = result.get(SCORES_OUTPUT).get().value as Array<Array<FloatArray>>
                    val candidates = ArrayList<Detection>(MAX_DETECTIONS)
                    for (query in boxes[0].indices) {
                        val classScores = scores[0][query]
                        var classIndex = -1
                        var confidence = 0f
                        for (index in classScores.indices) {
                            if (classScores[index] > confidence) {
                                confidence = classScores[index]
                                classIndex = index
                            }
                        }
                        if (classIndex < 0 || confidence < threshold) continue

                        val box = boxes[0][query]
                        val centerX = box[0]
                        val centerY = box[1]
                        val width = box[2]
                        val height = box[3]
                        if (!centerX.isFinite() || !centerY.isFinite() ||
                            !width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f
                        ) continue

                        val label = labels.optString(classIndex.toString()).ifBlank { "Object" }
                        candidates += Detection(
                            label = label,
                            confidence = confidence.coerceIn(0f, 1f),
                            left = (centerX - width / 2f).coerceIn(0f, 1f),
                            top = (centerY - height / 2f).coerceIn(0f, 1f),
                            right = (centerX + width / 2f).coerceIn(0f, 1f),
                            bottom = (centerY + height / 2f).coerceIn(0f, 1f),
                        )
                    }
                    return suppressOverlaps(candidates)
                }
            }
        } finally {
            if (resized !== bitmap) resized.recycle()
        }
    }

    override fun close() {
        session.close()
    }

    private fun suppressOverlaps(candidates: List<Detection>): List<Detection> {
        val kept = ArrayList<Detection>(MAX_DETECTIONS)
        for (candidate in candidates.sortedByDescending { it.confidence }) {
            if (kept.none { intersectionOverUnion(it, candidate) > NMS_IOU_THRESHOLD }) {
                kept += candidate
                if (kept.size == MAX_DETECTIONS) break
            }
        }
        return kept
    }

    private fun intersectionOverUnion(first: Detection, second: Detection): Float {
        val intersectionWidth = max(0f, minOf(first.right, second.right) - max(first.left, second.left))
        val intersectionHeight = max(0f, minOf(first.bottom, second.bottom) - max(first.top, second.top))
        val intersection = intersectionWidth * intersectionHeight
        val firstArea = (first.right - first.left) * (first.bottom - first.top)
        val secondArea = (second.right - second.left) * (second.bottom - second.top)
        val union = firstArea + secondArea - intersection
        return if (union > 0f) intersection / union else 0f
    }

    private companion object {
        const val MODEL_ASSET = "openimages_ed_s_640.onnx"
        const val LABELS_ASSET = "openimages_ed_s_640.names.json"
        const val MODEL_BYTES = 42_301_473L
        const val INPUT_NAME = "images"
        const val BOXES_OUTPUT = "boxes"
        const val SCORES_OUTPUT = "scores"
        const val INPUT_SIZE = 640
        const val NMS_IOU_THRESHOLD = 0.7f
        const val MAX_DETECTIONS = 30
        const val INFERENCE_THREADS = 2
    }
}

class CameraFrameAnalyzer(
    context: Context,
    private val settingsProvider: () -> DetectionSettings,
    private val includePreviewFrame: () -> Boolean,
    private val onResult: (List<Detection>, Int, Int, Bitmap?) -> Unit,
    private val onError: (String) -> Unit,
) : ImageAnalysis.Analyzer, Closeable {
    private val appContext = context.applicationContext
    private var detector: FrameDetector? = null
    private var activeModel: DetectorModel? = null
    private var failedModel: DetectorModel? = null
    private var lastProcessedAt = 0L

    override fun analyze(image: ImageProxy) {
        val settings = settingsProvider()
        if (failedModel == settings.model) {
            image.close()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastProcessedAt < settings.model.minimumFrameIntervalMillis) {
            image.close()
            return
        }
        lastProcessedAt = now

        var bitmap: Bitmap? = null
        try {
            bitmap = image.toRgbaBitmap().rotate(image.imageInfo.rotationDegrees)
            if (activeModel != settings.model) {
                detector?.close()
                detector = when (settings.model) {
                    DetectorModel.STANDARD -> StandardObjectDetector(appContext)
                    DetectorModel.ADVANCED -> OpenImagesDetector(appContext)
                }
                activeModel = settings.model
            }
            val detections = requireNotNull(detector).detect(bitmap, settings.threshold)
            failedModel = null
            val previewFrame = if (includePreviewFrame()) {
                val scale = minOf(1f, 480f / maxOf(bitmap.width, bitmap.height))
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                    (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                null
            }
            onResult(detections, bitmap.width, bitmap.height, previewFrame)
        } catch (error: Exception) {
            failedModel = settings.model
            onError(error.message?.let { "Object detector error: $it" } ?: "Object detector could not process the camera frame.")
        } finally {
            bitmap?.recycle()
            image.close()
        }
    }

    override fun close() {
        detector?.close()
        detector = null
        activeModel = null
        failedModel = null
    }
}

private fun ImageProxy.toRgbaBitmap(): Bitmap {
    val plane = planes.first()
    val buffer = plane.buffer
    val pixels = IntArray(width * height)
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    for (y in 0 until height) {
        for (x in 0 until width) {
            val offset = y * rowStride + x * pixelStride
            val red = buffer.get(offset).toInt() and 0xFF
            val green = buffer.get(offset + 1).toInt() and 0xFF
            val blue = buffer.get(offset + 2).toInt() and 0xFF
            val alpha = buffer.get(offset + 3).toInt() and 0xFF
            pixels[y * width + x] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

private fun Bitmap.rotate(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true).also { if (it !== this) recycle() }
}
