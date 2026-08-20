package com.agri.assistant.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.Closeable

/**
 * Extracts text from PDFs using PDFBox Android port for embedded text extraction,
 * with fallback to PdfRenderer + OCR for scanned/image-based PDFs.
 */
class SoilReportPdfExtractor(
    private val context: Context
) {

    companion object {
        private const val TAG = "SoilPdfExtractor"
        private const val MAX_PAGES = 20
        private const val OCR_SCALE = 2f
        private const val MIN_EMBEDDED_TEXT_LENGTH = 50
        private var isInitialized = false
    }

    data class PdfExtractionResult(
        val embeddedText: String,
        val pageBitmaps: List<Bitmap>,
        val pageTexts: List<String>,
        val totalPages: Int,
        val error: String? = null,
        val usedEmbeddedText: Boolean = false
    )

    private fun ensureInitialized() {
        if (!isInitialized) {
            synchronized(this) {
                if (!isInitialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    isInitialized = true
                    Log.d(TAG, "PDFBoxResourceLoader initialized")
                }
            }
        }
    }

    fun extractPdf(uri: Uri): PdfExtractionResult {

        ensureInitialized()

        var fileDescriptor: android.os.ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        var inputStream: java.io.InputStream? = null
        var pdDocument: PDDocument? = null

        return try {

            // First, try to extract embedded text using PDFBox Android
            Log.d(TAG, "Attempting embedded text extraction with PDFBox Android for URI: $uri")
            inputStream = context.contentResolver.openInputStream(uri)
            if (inputStream == null) {
                return PdfExtractionResult(
                    embeddedText = "",
                    pageBitmaps = emptyList(),
                    pageTexts = emptyList(),
                    totalPages = 0,
                    error = "Could not open PDF input stream"
                )
            }

            Log.d(TAG, "InputStream opened successfully, loading PDF document")
            pdDocument = PDDocument.load(inputStream)
            val pageCount = pdDocument.numberOfPages
            Log.d(TAG, "PDFBox loaded PDF with $pageCount pages")

            if (pageCount <= 0) {
                return PdfExtractionResult(
                    embeddedText = "",
                    pageBitmaps = emptyList(),
                    pageTexts = emptyList(),
                    totalPages = 0,
                    error = "PDF is empty (no pages)"
                )
            }

            val stripper = PDFTextStripper()
            stripper.setSortByPosition(true)
            stripper.setStartPage(1)
            stripper.setEndPage(minOf(pageCount, MAX_PAGES))

            val extractedText = stripper.getText(pdDocument).trim()
            Log.d(TAG, "Extracted embedded text length: ${extractedText.length}")
            if (extractedText.isNotEmpty()) {
                val preview = extractedText.take(200).replace("\n", " ")
                Log.d(TAG, "Embedded text preview: $preview...")
            }

            // Close PDFBox resources before potentially opening PdfRenderer
            closeQuietly(pdDocument)
            pdDocument = null
            closeQuietly(inputStream)
            inputStream = null

            // If we got substantial embedded text, use it directly (no OCR needed)
            if (extractedText.length >= MIN_EMBEDDED_TEXT_LENGTH) {
                Log.d(TAG, "Sufficient embedded text found (${extractedText.length} chars), skipping OCR")
                return PdfExtractionResult(
                    embeddedText = extractedText,
                    pageBitmaps = emptyList(),
                    pageTexts = listOf(extractedText),
                    totalPages = pageCount,
                    error = null,
                    usedEmbeddedText = true
                )
            }

            Log.d(TAG, "Embedded text too short (${extractedText.length} chars), falling back to OCR")

            // Fallback: render pages as bitmaps for OCR
            fileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            if (fileDescriptor == null) {
                return PdfExtractionResult(
                    embeddedText = extractedText, // Return what we got
                    pageBitmaps = emptyList(),
                    pageTexts = if (extractedText.isNotEmpty()) listOf(extractedText) else emptyList(),
                    totalPages = pageCount,
                    error = "Could not open PDF file descriptor for OCR fallback"
                )
            }

            renderer = PdfRenderer(fileDescriptor)
            val rendererPageCount = renderer.pageCount
            Log.d(TAG, "PdfRenderer page count: $rendererPageCount")

            val pageBitmaps = mutableListOf<Bitmap>()
            val pagesToProcess = minOf(rendererPageCount, MAX_PAGES)

            for (i in 0 until pagesToProcess) {
                val page = renderer.openPage(i)
                try {
                    val width = (page.width * OCR_SCALE).toInt()
                    val height = (page.height * OCR_SCALE).toInt()

                    val bitmap = Bitmap.createBitmap(
                        width,
                        height,
                        Bitmap.Config.ARGB_8888
                    )

                    val matrix = Matrix().apply {
                        setScale(OCR_SCALE, OCR_SCALE)
                    }

                    page.render(
                        bitmap,
                        null,
                        matrix,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                    )

                    pageBitmaps.add(bitmap)
                    Log.d(TAG, "Rendered page ${i + 1}/$pagesToProcess: ${width}x${height}")

                } finally {
                    page.close()
                }
            }

            PdfExtractionResult(
                embeddedText = extractedText,
                pageBitmaps = pageBitmaps,
                pageTexts = if (extractedText.isNotEmpty()) listOf(extractedText) else emptyList(),
                totalPages = rendererPageCount,
                error = null,
                usedEmbeddedText = false
            )

        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Out of memory while processing PDF", e)
            PdfExtractionResult(
                embeddedText = "",
                pageBitmaps = emptyList(),
                pageTexts = emptyList(),
                totalPages = 0,
                error = "PDF is too large to process. Try a smaller file."
            )

        } catch (e: Exception) {
            Log.e(TAG, "Error processing PDF", e)
            PdfExtractionResult(
                embeddedText = "",
                pageBitmaps = emptyList(),
                pageTexts = emptyList(),
                totalPages = 0,
                error = "Error processing PDF: ${e.message}"
            )

        } finally {
            closeQuietly(pdDocument)
            closeQuietly(inputStream)
            try {
                renderer?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Could not close PDF renderer", e)
            }
            try {
                fileDescriptor?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Could not close PDF file descriptor", e)
            }
        }
    }

    private fun closeQuietly(closeable: Closeable?) {
        closeable?.let {
            try {
                it.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing resource", e)
            }
        }
    }
}