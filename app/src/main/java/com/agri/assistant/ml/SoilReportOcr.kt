package com.agri.assistant.ml

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrBlock(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val page: Int = 1
) {
    val width: Int
        get() = right - left

    val height: Int
        get() = bottom - top

    val centerX: Float
        get() = (left + right) / 2f

    val centerY: Float
        get() = (top + bottom) / 2f
}

class SoilReportOcr {

    private var recognizer: TextRecognizer? = null

    fun initialize() {
        if (recognizer == null) {
            recognizer = TextRecognition.getClient(
                TextRecognizerOptions.DEFAULT_OPTIONS
            )
        }
    }

    suspend fun processImage(bitmap: Bitmap): OcrResult {
        val rec = recognizer

        if (rec == null) {
            return OcrResult(
                text = "",
                error = "OCR not initialized. Call initialize() first."
            )
        }

        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = runRecognition(rec, image)

            val blocks = mutableListOf<OcrBlock>()

            for (textBlock in result.textBlocks) {
                for (line in textBlock.lines) {
                    val box = line.boundingBox
                    val lineText = line.text.trim()

                    if (box != null && lineText.isNotEmpty()) {
                        blocks.add(
                            OcrBlock(
                                text = lineText,
                                left = box.left,
                                top = box.top,
                                right = box.right,
                                bottom = box.bottom,
                                page = 1
                            )
                        )

                        Log.d(
                            "SoilReportOcr",
                            "OCR_BLOCK text='$lineText' " +
                                    "x=${box.left} y=${box.top} " +
                                    "w=${box.width()} h=${box.height()}"
                        )
                    }
                }
            }

            OcrResult(
                text = result.text,
                blocks = blocks,
                error = null,
                pageCount = 1
            )

        } catch (e: Exception) {
            Log.e("SoilReportOcr", "OCR failed", e)

            OcrResult(
                text = "",
                error = "OCR failed: ${e.message}"
            )
        }
    }

    suspend fun processPdfPage(bitmap: Bitmap): String {
        val result = processImage(bitmap)
        return if (result.error == null) result.text else ""
    }

    suspend fun processPdfPages(
        bitmaps: List<Bitmap>
    ): OcrResult {

        if (bitmaps.isEmpty()) {
            return OcrResult(
                text = "",
                error = "No PDF pages to process"
            )
        }

        val allText = StringBuilder()
        val allBlocks = mutableListOf<OcrBlock>()
        var lastError: String? = null

        for (i in bitmaps.indices) {
            val pageBitmap = bitmaps[i]

            val result = processImage(pageBitmap)

            if (result.text.isNotEmpty()) {
                allText.append("--- PAGE ${i + 1} ---\n")
                allText.append(result.text)
                allText.append("\n")
            }

            allBlocks.addAll(
                result.blocks.map {
                    it.copy(page = i + 1)
                }
            )

            if (result.error != null) {
                lastError = result.error
            }

            if (!pageBitmap.isRecycled) {
                pageBitmap.recycle()
            }
        }

        return OcrResult(
            text = allText.toString().trim(),
            blocks = allBlocks,
            error = if (allText.isEmpty()) lastError else null,
            pageCount = bitmaps.size
        )
    }

    private suspend fun runRecognition(
        recognizer: TextRecognizer,
        image: InputImage
    ): Text {
        return suspendCancellableCoroutine { continuation ->

            recognizer
                .process(image)
                .addOnSuccessListener { result ->
                    if (continuation.isActive) {
                        continuation.resume(result)
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }
    }

    fun close() {
        recognizer?.close()
        recognizer = null
    }

    data class OcrResult(
        val text: String,
        val error: String?,
        val pageCount: Int = 1,
        val blocks: List<OcrBlock> = emptyList()
    )

    companion object {
        fun isModelAvailable(): Boolean {
            return try {
                TextRecognition.getClient(
                    TextRecognizerOptions.DEFAULT_OPTIONS
                )
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}