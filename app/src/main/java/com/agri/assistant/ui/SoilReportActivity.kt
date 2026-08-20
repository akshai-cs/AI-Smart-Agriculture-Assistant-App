package com.agri.assistant.ui

import android.util.Log
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.agri.assistant.R
import com.agri.assistant.ml.SoilInterpretation
import com.agri.assistant.ml.SoilInterpretationEngine
import com.agri.assistant.ml.SoilParameter
import com.agri.assistant.ml.SoilReportOcr
import com.agri.assistant.ml.SoilReportParser
import com.agri.assistant.ml.SoilReportPdfExtractor
import com.agri.assistant.ml.SoilReportResult
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SoilReportActivity : AppCompatActivity() {

    private lateinit var ocr: SoilReportOcr
    private lateinit var pdfExtractor: SoilReportPdfExtractor
    private lateinit var interpretationEngine: SoilInterpretationEngine

    private lateinit var tvTitle: TextView
    private lateinit var btnUploadPdf: MaterialButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tvProgress: TextView
    private lateinit var resultSection: ScrollView
    private lateinit var actionSection: LinearLayout
    private lateinit var tvWarning: TextView

    private lateinit var tvPHValue: TextView
    private lateinit var tvPHStatus: TextView
    private lateinit var tvNValue: TextView
    private lateinit var tvNStatus: TextView
    private lateinit var tvPValue: TextView
    private lateinit var tvPStatus: TextView
    private lateinit var tvKValue: TextView
    private lateinit var tvKStatus: TextView
    private lateinit var tvAllParams: TextView
    private lateinit var tvSoilCondition: TextView
    private lateinit var tvRecommendations: TextView

    private var currentResult: SoilReportResult? = null

    private val pdfPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            processPdf(it)
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } ?: run {
            Toast.makeText(this, getString(R.string.dlg_no_pdf_selected), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_soil_report)

        ocr = SoilReportOcr()
        pdfExtractor = SoilReportPdfExtractor(this)
        interpretationEngine = SoilInterpretationEngine()

        initializeViews()
        setupListeners()
    }

    override fun onDestroy() {
        super.onDestroy()
        ocr.close()
    }

    private fun initializeViews() {
        tvTitle = findViewById(R.id.tvTitle)
        btnUploadPdf = findViewById(R.id.btnUploadPdf)
        progressBar = findViewById(R.id.progressBar)
        tvProgress = findViewById(R.id.tvProgress)
        resultSection = findViewById(R.id.resultSection)
        actionSection = findViewById(R.id.actionSection)
        tvWarning = findViewById(R.id.tvWarning)

        tvPHValue = findViewById(R.id.tvPHValue)
        tvPHStatus = findViewById(R.id.tvPHStatus)
        tvNValue = findViewById(R.id.tvNValue)
        tvNStatus = findViewById(R.id.tvNStatus)
        tvPValue = findViewById(R.id.tvPValue)
        tvPStatus = findViewById(R.id.tvPStatus)
        tvKValue = findViewById(R.id.tvKValue)
        tvKStatus = findViewById(R.id.tvKStatus)
        tvAllParams = findViewById(R.id.tvAllParams)
        tvSoilCondition = findViewById(R.id.tvSoilCondition)
        tvRecommendations = findViewById(R.id.tvRecommendations)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { onBackPressed() }
    }

    private fun setupListeners() {
        btnUploadPdf.setOnClickListener {
            pdfPicker.launch(arrayOf("application/pdf"))
        }

        findViewById<MaterialButton>(R.id.btnViewText).setOnClickListener {
            showExtractedTextDialog()
        }

        findViewById<MaterialButton>(R.id.btnEditValues).setOnClickListener {
            showEditValuesDialog()
        }
    }

    private fun processPdf(uri: Uri) {
        val fileSize = getFileSize(uri)

        if (fileSize != null && fileSize > 50 * 1024 * 1024) {
            showError("PDF is too large (${String.format("%.1f", fileSize / (1024 * 1024.0))} MB). Please use a smaller file.")
            return
        }

        setProcessing(true, "Extracting text from PDF...")

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val extractionResult = withContext(Dispatchers.IO) {
                    pdfExtractor.extractPdf(uri)
                }

                if (extractionResult.error != null) {
                    showError("PDF extraction failed: ${extractionResult.error}")
                    return@launch
                }

                Log.d("SoilReportActivity", "PDF extraction complete: pages=${extractionResult.totalPages}, embeddedTextLength=${extractionResult.embeddedText.length}, usedEmbeddedText=${extractionResult.usedEmbeddedText}")

                // If we have embedded text, use it directly
                if (extractionResult.usedEmbeddedText && extractionResult.embeddedText.isNotBlank()) {
                    Log.d("SoilReportActivity", "Using embedded text from PDF (length: ${extractionResult.embeddedText.length})")
                    val preview = extractionResult.embeddedText.take(300).replace("\n", " ")
                    Log.d("SoilReportActivity", "Embedded text preview: $preview")
                    processExtractedText(extractionResult.embeddedText, SoilReportResult.SourceType.PDF_TEXT)
                    return@launch
                }

                // Fallback: OCR on rendered pages
                if (extractionResult.pageBitmaps.isEmpty()) {
                    // If we have some embedded text but it was too short, try using it anyway
                    if (extractionResult.embeddedText.isNotBlank()) {
                        Log.w("SoilReportActivity", "No pages rendered for OCR, using minimal embedded text")
                        processExtractedText(extractionResult.embeddedText, SoilReportResult.SourceType.PDF_TEXT)
                        return@launch
                    }
                    showError("No pages found in PDF.")
                    return@launch
                }

                val ocr = ocr
                ocr.initialize()
                setProcessing(true, "Running OCR on ${extractionResult.pageBitmaps.size} pages...")

                val ocrResult = withContext(Dispatchers.IO) {
                    ocr.processPdfPages(extractionResult.pageBitmaps)
                }

                if (ocrResult.error != null && ocrResult.text.isBlank()) {
                    // If OCR failed but we have some embedded text, use that as last resort
                    if (extractionResult.embeddedText.isNotBlank()) {
                        Log.w("SoilReportActivity", "OCR failed, falling back to minimal embedded text")
                        processExtractedText(extractionResult.embeddedText, SoilReportResult.SourceType.PDF_TEXT)
                        return@launch
                    }
                    showError("OCR failed: ${ocrResult.error}")
                    return@launch
                }

                val text = ocrResult.text
                Log.d("SoilReportActivity", "OCR extracted text length: ${text.length}")
                if (text.isNotEmpty()) {
                    val preview = text.take(300).replace("\n", " ")
                    Log.d("SoilReportActivity", "OCR text preview: $preview")
                }
                processExtractedText(text, SoilReportResult.SourceType.PDF_OCR)

            } catch (e: Exception) {
                Log.e("SoilReportActivity", "Error processing PDF", e)
                showError("Error processing PDF: ${e.message}")
            }
        }
    }

    private fun processExtractedText(text: String, sourceType: SoilReportResult.SourceType) {
        setProcessing(false, "")

        if (text.isBlank()) {
            showError("No text could be extracted from the document.")
            return
        }

        Log.d("SoilReportActivity", "Processing extracted text (length: ${text.length}, source: $sourceType)")
        val parameters = SoilReportParser.parse(text)
        val interpretation = interpretationEngine.interpret(parameters)

        // Log detected parameters
        for (p in parameters) {
            if (p.isDetected) {
                Log.d("SoilReportActivity", "DETECTED: ${p.name} = ${p.value} ${p.unit} (confidence: ${p.confidence})")
            } else {
                Log.d("SoilReportActivity", "NOT DETECTED: ${p.name}")
            }
        }

        currentResult = SoilReportResult(
            parameters = parameters,
            interpretation = interpretation,
            rawText = text,
            sourceType = sourceType
        )

        displayResult()
    }

    private fun displayResult() {
        val result = currentResult ?: return
        val interpretation = result.interpretation
        resultSection.visibility = View.VISIBLE
        actionSection.visibility = View.VISIBLE

        val pH = result.pH
        val pHStatus = pH?.let { interpretation.getStatus("pH") } ?: SoilInterpretation.ParameterStatus.UNKNOWN
        tvPHValue.text = pH?.displayValue ?: getString(R.string.not_detected)
        tvPHStatus.text = formatStatus(pHStatus)
        applyStatusColor(tvPHValue, pHStatus, pH)
        applyStatusColor(tvPHStatus, pHStatus, pH)

        val n = result.nitrogen
        val nStatus = n?.let { interpretation.getStatus("Nitrogen") } ?: SoilInterpretation.ParameterStatus.UNKNOWN
        tvNValue.text = n?.displayValue ?: getString(R.string.not_detected)
        tvNStatus.text = formatStatus(nStatus)
        applyStatusColor(tvNValue, nStatus, n)
        applyStatusColor(tvNStatus, nStatus, n)

        val p = result.phosphorus
        val pStatus = p?.let { interpretation.getStatus("Phosphorus") } ?: SoilInterpretation.ParameterStatus.UNKNOWN
        tvPValue.text = p?.displayValue ?: getString(R.string.not_detected)
        tvPStatus.text = formatStatus(pStatus)
        applyStatusColor(tvPValue, pStatus, p)
        applyStatusColor(tvPStatus, pStatus, p)

        val k = result.potassium
        val kStatus = k?.let { interpretation.getStatus("Potassium") } ?: SoilInterpretation.ParameterStatus.UNKNOWN
        tvKValue.text = k?.displayValue ?: getString(R.string.not_detected)
        tvKStatus.text = formatStatus(kStatus)
        applyStatusColor(tvKValue, kStatus, k)
        applyStatusColor(tvKStatus, kStatus, k)

        val allParams = result.parameters.filter { !it.isDetected }
        tvAllParams.text = if (allParams.isNotEmpty()) {
            buildString {
                append("${getString(R.string.detected_params_header)}\n")
                for (param in result.parameters) {
                    if (param.isDetected) {
                        append("${param.displayName}: ${param.displayValue}\n")
                    }
                }
                append("\n${getString(R.string.not_detected_header)}\n")
                for (param in allParams) {
                    append("${param.displayName}: ${getString(R.string.not_detected)}\n")
                }
            }
        } else {
            getString(R.string.all_params_detected)
        }

        val conditionText = buildString {
            append(result.interpretation.overallSummary)
            append("\n\n")
            val missing = result.parameters.count { !it.isDetected }
            if (missing > 0) {
                append("WARNING: $missing parameter(s) could not be detected. ")
                append("Consider discussing application rates with a local agricultural expert.\n")
            }
        }
        tvSoilCondition.text = conditionText

        tvRecommendations.text = result.interpretation.recommendations.joinToString("\n") { "• $it" }

        val hasDetected = result.parameters.any { it.isDetected }
        tvWarning.visibility = if (hasDetected && allParams.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun applyStatusColor(textView: TextView, status: SoilInterpretation.ParameterStatus, param: SoilParameter?) {
        if (param == null || !param.isDetected) {
            textView.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            return
        }
        textView.setTextColor(getStatusColor(status))
    }

    private fun getStatusColor(status: SoilInterpretation.ParameterStatus): Int {
        return when (status) {
            SoilInterpretation.ParameterStatus.VERY_LOW,
            SoilInterpretation.ParameterStatus.LOW,
            SoilInterpretation.ParameterStatus.ACIDIC,
            SoilInterpretation.ParameterStatus.STRONGLY_ACIDIC,
            SoilInterpretation.ParameterStatus.SLIGHTLY_ACIDIC ->
                ContextCompat.getColor(this, R.color.status_danger)
            SoilInterpretation.ParameterStatus.HIGH,
            SoilInterpretation.ParameterStatus.VERY_HIGH,
            SoilInterpretation.ParameterStatus.ALKALINE,
            SoilInterpretation.ParameterStatus.STRONGLY_ALKALINE,
            SoilInterpretation.ParameterStatus.SLIGHTLY_ALKALINE ->
                ContextCompat.getColor(this, R.color.status_warning)
            SoilInterpretation.ParameterStatus.MEDIUM,
            SoilInterpretation.ParameterStatus.NEUTRAL ->
                ContextCompat.getColor(this, R.color.status_healthy)
            else -> ContextCompat.getColor(this, R.color.text_secondary)
        }
    }

    private fun formatStatus(status: SoilInterpretation.ParameterStatus): String {
        return when (status) {
            SoilInterpretation.ParameterStatus.STRONGLY_ACIDIC -> "Strongly acidic"
            SoilInterpretation.ParameterStatus.ACIDIC -> "Acidic"
            SoilInterpretation.ParameterStatus.SLIGHTLY_ACIDIC -> "Slightly acidic"
            SoilInterpretation.ParameterStatus.NEUTRAL -> "Neutral"
            SoilInterpretation.ParameterStatus.SLIGHTLY_ALKALINE -> "Slightly alkaline"
            SoilInterpretation.ParameterStatus.ALKALINE -> "Alkaline"
            SoilInterpretation.ParameterStatus.STRONGLY_ALKALINE -> "Strongly alkaline"
            SoilInterpretation.ParameterStatus.VERY_LOW -> "Very Low"
            SoilInterpretation.ParameterStatus.LOW -> "Low"
            SoilInterpretation.ParameterStatus.MEDIUM -> "Medium"
            SoilInterpretation.ParameterStatus.HIGH -> "High"
            SoilInterpretation.ParameterStatus.VERY_HIGH -> "Very High"
            SoilInterpretation.ParameterStatus.UNKNOWN -> "?"
        }
    }

    private fun showExtractedTextDialog() {
        val result = currentResult ?: return
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.extracted_text_title)
            .setMessage(result.rawText)
            .setPositiveButton(R.string.close) { d, _ -> d.dismiss() }
            .create()
        dialog.show()
    }

    private fun showEditValuesDialog() {
        val result = currentResult ?: return
        val params = result.parameters.toMutableList()

        val dialog = AlertDialog.Builder(this)
        dialog.setTitle(R.string.edit_values_title)

        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_values, null)
        val pHInput = dialogView.findViewById<TextInputEditText>(R.id.etPH)
        val nInput = dialogView.findViewById<TextInputEditText>(R.id.etN)
        val pInput = dialogView.findViewById<TextInputEditText>(R.id.etP)
        val kInput = dialogView.findViewById<TextInputEditText>(R.id.etK)

        pHInput.setText(result.pH?.value?.toString() ?: "")
        nInput.setText(result.nitrogen?.value?.toString() ?: "")
        pInput.setText(result.phosphorus?.value?.toString() ?: "")
        kInput.setText(result.potassium?.value?.toString() ?: "")

        dialog.setView(dialogView)
        dialog.setPositiveButton(R.string.btn_save) { _, _ ->
            pHInput.text.toString().toDoubleOrNull()?.let {
                params.replaceAll { p ->
                    if (p.name == "pH") p.copyWithUserValue(it) else p
                }
            }
            nInput.text.toString().toDoubleOrNull()?.let {
                params.replaceAll { p ->
                    if (p.name == "Nitrogen") p.copyWithUserValue(it) else p
                }
            }
            pInput.text.toString().toDoubleOrNull()?.let {
                params.replaceAll { p ->
                    if (p.name == "Phosphorus") p.copyWithUserValue(it) else p
                }
            }
            kInput.text.toString().toDoubleOrNull()?.let {
                params.replaceAll { p ->
                    if (p.name == "Potassium") p.copyWithUserValue(it) else p
                }
            }

            val newInterpretation = interpretationEngine.interpret(params)
            currentResult = result.copy(
                parameters = params,
                interpretation = newInterpretation
            )
            displayResult()
        }
        dialog.setNegativeButton(R.string.cancel, null)
        dialog.show()
    }

    private fun setProcessing(show: Boolean, message: String) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
        tvProgress.visibility = if (show) View.VISIBLE else View.GONE
        tvProgress.text = message
        btnUploadPdf.isEnabled = !show
    }

    private fun showError(message: String) {
        setProcessing(false, "")
        resultSection.visibility = View.GONE
        actionSection.visibility = View.GONE
        tvWarning.visibility = View.GONE
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun loadBitmapFromUri(uri: Uri): Bitmap? {
        return try {
            val inputStream = contentResolver.openInputStream(uri)
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(source)
            } else {
                BitmapFactory.decodeStream(inputStream)
            }
            bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun getFileSize(uri: Uri): Long? {
        return try {
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val idx = it.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) {
                        return it.getLong(idx)
                    }
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }
}