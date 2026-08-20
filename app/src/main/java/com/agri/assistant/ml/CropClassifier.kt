package com.agri.assistant.ml

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class CropClassifier(private val context: Context) {

    private var interpreter: Interpreter? = null
    private val inputSize = 224
    private val pixelSize = 3
    private val labels = mutableListOf<String>()
    private val cropToDiseaseIndices = mutableMapOf<String, IntArray>()

    companion object {
        const val MODEL_FILE = "crop_classifier.tflite"
        const val LABELS_FILE = "crop_labels.txt"
        const val MIN_CROP_CONFIDENCE = 0.50f
    }

    init {
        try {
            interpreter = Interpreter(loadModelFile(MODEL_FILE))
            loadLabels(LABELS_FILE)
            buildCropToDiseaseMapping()

            Log.d(
                "CROP_CLASSIFIER",
                "Loaded ${labels.size} crop labels"
            )

            Log.d(
                "CROP_CLASSIFIER",
                "Crop-to-disease mapping built for ${cropToDiseaseIndices.size} crops"
            )

        } catch (e: Exception) {
            e.printStackTrace()
            interpreter?.close()
            interpreter = null
            labels.clear()
            cropToDiseaseIndices.clear()
        }
    }

    val isModelAvailable: Boolean
        get() = interpreter != null && labels.size == 14

    private fun buildCropToDiseaseMapping() {

        val diseaseLabels = DiseaseKnowledgeBase.getAllLabels()

        for (crop in labels) {

            val cropKey = crop
                .replace(" ", "_")
                .replace(", ", ",_")

            val indices = diseaseLabels
                .withIndex()
                .filter {
                    it.value.startsWith(cropKey + "___")
                }
                .map {
                    it.index
                }
                .toIntArray()

            if (indices.isNotEmpty()) {

                cropToDiseaseIndices[crop] = indices

                Log.d(
                    "CROP_MAP",
                    "Crop '$crop' (key='$cropKey') " +
                            "maps to disease indices: ${indices.joinToString()}"
                )

            } else {

                Log.w(
                    "CROP_MAP",
                    "Crop '$crop' (key='$cropKey') " +
                            "has NO matching disease classes!"
                )
            }
        }
    }

    private fun loadModelFile(filename: String): MappedByteBuffer {

        val assetFileDescriptor =
            context.assets.openFd(filename)

        val inputStream =
            FileInputStream(assetFileDescriptor.fileDescriptor)

        val fileChannel =
            inputStream.channel

        val startOffset =
            assetFileDescriptor.startOffset

        val declaredLength =
            assetFileDescriptor.declaredLength

        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY,
            startOffset,
            declaredLength
        )
    }

    private fun loadLabels(filename: String) {

        try {

            context.assets
                .open(filename)
                .bufferedReader()
                .useLines { lines ->

                    labels.addAll(
                        lines
                            .filter { it.isNotBlank() }
                            .toList()
                    )
                }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun classify(bitmap: Bitmap): ClassificationResult {

        if (!isModelAvailable) {

            return ClassificationResult(
                "Unknown",
                0f,
                -1,
                FloatArray(0)
            )
        }

        val resizedBitmap =
            Bitmap.createScaledBitmap(
                bitmap,
                inputSize,
                inputSize,
                true
            )

        val byteBuffer =
            convertBitmapToByteBuffer(resizedBitmap)

        val output =
            Array(1) {
                FloatArray(labels.size)
            }

        try {

            interpreter?.run(
                byteBuffer,
                output
            )

            val probabilities =
                output[0]

            val maxIndex =
                probabilities.indices.maxByOrNull {
                    probabilities[it]
                } ?: 0

            val confidence =
                probabilities[maxIndex]

            val predictedCrop =
                if (maxIndex < labels.size) {
                    labels[maxIndex]
                } else {
                    "Unknown"
                }

            Log.d(
                "CROP_PRED",
                "Crop probs: ${
                    probabilities.joinToString(", ") {
                        String.format("%.3f", it)
                    }
                }"
            )

            Log.d(
                "CROP_PRED",
                "Predicted crop: $predictedCrop " +
                        "(index=$maxIndex, conf=$confidence)"
            )

            return ClassificationResult(
                crop = predictedCrop,
                confidence = confidence,
                cropIndex = maxIndex,
                allProbabilities = probabilities.clone()
            )

        } catch (e: Exception) {

            e.printStackTrace()

            return ClassificationResult(
                "Unknown",
                0f,
                -1,
                FloatArray(0)
            )
        }
    }

    fun getDiseaseIndicesForCrop(
        crop: String
    ): IntArray? {
        return cropToDiseaseIndices[crop]
    }

    fun filterDiseaseProbabilities(
        diseaseProbs: FloatArray,
        crop: String
    ): FloatArray {

        val cropIndices =
            cropToDiseaseIndices[crop]
                ?: return FloatArray(diseaseProbs.size) {
                    0f
                }

        val filtered =
            FloatArray(diseaseProbs.size) {
                0f
            }

        for (idx in cropIndices) {

            if (idx < diseaseProbs.size) {
                filtered[idx] =
                    diseaseProbs[idx]
            }
        }

        return filtered
    }

    private fun convertBitmapToByteBuffer(
        bitmap: Bitmap
    ): ByteBuffer {

        val byteBuffer =
            ByteBuffer.allocateDirect(
                4 *
                        inputSize *
                        inputSize *
                        pixelSize
            )

        byteBuffer.order(
            ByteOrder.nativeOrder()
        )

        val intValues =
            IntArray(
                inputSize * inputSize
            )

        bitmap.getPixels(
            intValues,
            0,
            bitmap.width,
            0,
            0,
            bitmap.width,
            bitmap.height
        )

        for (pixelValue in intValues) {

            byteBuffer.putFloat(
                ((pixelValue shr 16) and 0xFF) /
                        255.0f
            )

            byteBuffer.putFloat(
                ((pixelValue shr 8) and 0xFF) /
                        255.0f
            )

            byteBuffer.putFloat(
                (pixelValue and 0xFF) /
                        255.0f
            )
        }

        return byteBuffer
    }

    fun close() {

        interpreter?.close()
        interpreter = null
    }

    data class ClassificationResult(
        val crop: String,
        val confidence: Float,
        val cropIndex: Int,
        val allProbabilities: FloatArray
    ) {

        val isValid: Boolean
            get() =
                crop != "Unknown" &&
                        confidence >= MIN_CROP_CONFIDENCE
    }
}