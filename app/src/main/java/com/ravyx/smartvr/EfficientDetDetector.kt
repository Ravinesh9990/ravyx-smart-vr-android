package com.ravyx.smartvr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.roundToInt

data class Detection(
    val label: String,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

class OpenImagesDetector(context: Context) : Closeable {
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

    fun detect(bitmap: Bitmap): List<Detection> {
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
                        if (classIndex < 0 || confidence < CONFIDENCE_THRESHOLD) continue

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

    companion object {
        private const val MODEL_ASSET = "openimages_ed_s_640.onnx"
        private const val LABELS_ASSET = "openimages_ed_s_640.names.json"
        private const val MODEL_BYTES = 42_301_473L
        private const val INPUT_NAME = "images"
        private const val BOXES_OUTPUT = "boxes"
        private const val SCORES_OUTPUT = "scores"
        private const val INPUT_SIZE = 640
        private const val CONFIDENCE_THRESHOLD = 0.35f
        private const val NMS_IOU_THRESHOLD = 0.7f
        private const val MAX_DETECTIONS = 30
        private const val INFERENCE_THREADS = 4
    }
}

class CameraFrameAnalyzer(
    context: Context,
    private val includePreviewFrame: () -> Boolean,
    private val onResult: (List<Detection>, Int, Int, Bitmap?) -> Unit,
    private val onError: (String) -> Unit,
) : ImageAnalysis.Analyzer, Closeable {
    private val appContext = context.applicationContext
    @Volatile private var detector: OpenImagesDetector? = null
    @Volatile private var failed = false

    override fun analyze(image: ImageProxy) {
        var bitmap: Bitmap? = null
        try {
            if (failed) return
            bitmap = image.toRgbaBitmap().rotate(image.imageInfo.rotationDegrees)
            val activeDetector = detector ?: synchronized(this) {
                detector ?: OpenImagesDetector(appContext).also { detector = it }
            }
            val detections = activeDetector.detect(bitmap)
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
            failed = true
            onError(error.message?.let { "Object detector error: $it" } ?: "Object detector could not process the camera frame.")
        } finally {
            bitmap?.recycle()
            image.close()
        }
    }

    override fun close() {
        detector?.close()
        detector = null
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
