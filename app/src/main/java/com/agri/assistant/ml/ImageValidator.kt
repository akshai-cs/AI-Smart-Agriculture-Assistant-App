package com.agri.assistant.ml

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.sqrt

class ImageValidator(private val context: Context) {

    data class ValidationResult(
        val valid: Boolean,
        val confidence: Float,
        val reason: String
    )

    companion object {
        private const val MODEL_FILE = "plant_validator.tflite"
        private const val LABELS_FILE = "validator_labels.txt"

        private const val MIN_DIMENSION = 100
        private const val SAMPLE_SIZE = 64
        private const val BLANK_STDDEV_THRESHOLD = 10.0
        private const val BLUR_VARIANCE_THRESHOLD = 40.0
        private const val PLANT_CONFIDENCE_THRESHOLD = 0.60f

        const val REASON_NOT_PLANT =
            "This image does not appear to be a plant/crop. Invalid image. Please upload a clear image of the crop/plant."
        const val REASON_LOW_RESOLUTION =
            "Image resolution is too low. Invalid image. Please upload a clear image of the crop/plant."
        const val REASON_BLANK =
            "Image appears blank. Invalid image. Please upload a clear image of the crop/plant."
        const val REASON_BLURRY =
            "Image is too blurry. Invalid image. Please upload a clear image of the crop/plant."
        const val REASON_MODEL_UNAVAILABLE =
            "Image validation model is not available. Please upload a clear image of the crop/plant."
    }

    private var interpreter: Interpreter? = null
    private val labels = mutableListOf<String>()
    private var plantIndex = 1

    init {
        try {
            interpreter = Interpreter(loadModelFile(MODEL_FILE))
            loadLabels(LABELS_FILE)
            val plant = labels.indexOfFirst { it.trim().equals("plant", ignoreCase = true) }
            if (plant >= 0) {
                plantIndex = plant
            } else if (labels.size >= 2) {
                plantIndex = 1
            }
        } catch (e: Exception) {
            e.printStackTrace()
            interpreter?.close()
            interpreter = null
            labels.clear()
        }
    }

    val isModelAvailable: Boolean
        get() = interpreter != null && labels.size >= 2

    fun validate(bitmap: Bitmap): ValidationResult {
        val qualityIssue = checkQuality(bitmap)
        if (qualityIssue != null) {
            return ValidationResult(valid = false, confidence = 0f, reason = qualityIssue)
        }

        if (!isModelAvailable) {
            return ValidationResult(valid = true, confidence = 0f, reason = REASON_MODEL_UNAVAILABLE)
        }

        val probabilities = runValidator(bitmap)
        if (probabilities == null || probabilities.size < 2) {
            return ValidationResult(valid = false, confidence = 0f, reason = REASON_MODEL_UNAVAILABLE)
        }

        val plantProbability = probabilities[plantIndex].coerceIn(0f, 1f)
        if (plantProbability < PLANT_CONFIDENCE_THRESHOLD) {
            return ValidationResult(valid = false, confidence = plantProbability, reason = REASON_NOT_PLANT)
        }

        return ValidationResult(valid = true, confidence = plantProbability, reason = "Valid plant/crop image")
    }

    private fun checkQuality(bitmap: Bitmap): String? {
        if (bitmap.width < MIN_DIMENSION || bitmap.height < MIN_DIMENSION) {
            return REASON_LOW_RESOLUTION
        }

        val sampled = Bitmap.createScaledBitmap(bitmap, SAMPLE_SIZE, SAMPLE_SIZE, true)

        try {
            val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
            sampled.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)

            val gray = FloatArray(pixels.size)
            var mean = 0.0
            for (i in pixels.indices) {
                val r = (pixels[i] shr 16) and 0xFF
                val g = (pixels[i] shr 8) and 0xFF
                val b = pixels[i] and 0xFF
                gray[i] = 0.299f * r + 0.587f * g + 0.114f * b
                mean += gray[i]
            }
            mean /= pixels.size

            var variance = 0.0
            for (value in gray) {
                variance += (value - mean) * (value - mean)
            }
            variance /= pixels.size

            if (sqrt(variance) < BLANK_STDDEV_THRESHOLD) {
                return REASON_BLANK
            }

            var laplacianSum = 0.0
            var laplacianSquares = 0.0
            var count = 0
            for (y in 1 until SAMPLE_SIZE - 1) {
                for (x in 1 until SAMPLE_SIZE - 1) {
                    val index = y * SAMPLE_SIZE + x
                    val laplacian = gray[index - SAMPLE_SIZE] + gray[index + SAMPLE_SIZE] +
                            gray[index - 1] + gray[index + 1] - 4 * gray[index]
                    laplacianSum += laplacian
                    laplacianSquares += laplacian * laplacian
                    count++
                }
            }

            val lapMean = laplacianSum / count
            val laplacianVariance = (laplacianSquares / count) - (lapMean * lapMean)

            if (laplacianVariance < BLUR_VARIANCE_THRESHOLD) {
                return REASON_BLURRY
            }

            return null
        } finally {
            if (sampled !== bitmap) {
                sampled.recycle()
            }
        }
    }

    private fun runValidator(bitmap: Bitmap): FloatArray? {
        val interpreter = interpreter ?: return null

        return try {
            val inputShape = interpreter.getInputTensor(0).shape()
            val inputHeight = if (inputShape.size > 1) inputShape[1].toInt() else 224
            val inputWidth = if (inputShape.size > 2) inputShape[2].toInt() else 224

            val resized = Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
            val buffer = ByteBuffer.allocateDirect(4 * inputWidth * inputHeight * 3)
            buffer.order(ByteOrder.nativeOrder())
            val intValues = IntArray(inputWidth * inputHeight)
            resized.getPixels(intValues, 0, inputWidth, 0, 0, inputWidth, inputHeight)

            for (pixelValue in intValues) {
                buffer.putFloat(((pixelValue shr 16) and 0xFF) / 255.0f)
                buffer.putFloat(((pixelValue shr 8) and 0xFF) / 255.0f)
                buffer.putFloat((pixelValue and 0xFF) / 255.0f)
            }

            if (resized !== bitmap) {
                resized.recycle()
            }

            val output = Array(1) { FloatArray(labels.size) }
            interpreter.run(buffer, output)
            output[0]
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun loadModelFile(filename: String): MappedByteBuffer {
        val assetFileDescriptor = context.assets.openFd(filename)
        val inputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = assetFileDescriptor.startOffset
        val declaredLength = assetFileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    private fun loadLabels(filename: String) {
        context.assets.open(filename).bufferedReader().useLines { lines ->
            labels.addAll(lines.filter { it.isNotBlank() }.toList())
        }
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}
