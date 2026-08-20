package com.agri.assistant.ui

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.agri.assistant.R
import com.agri.assistant.db.ReportDao
import com.agri.assistant.model.HistoryItem
import com.agri.assistant.model.PlantReport
import com.agri.assistant.model.SoilReport
import com.agri.assistant.utils.ImageUtils
import com.agri.assistant.utils.PdfUtils
import com.agri.assistant.utils.SessionManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File

class ReportsActivity : AppCompatActivity() {
    private lateinit var reportDao: ReportDao
    private lateinit var session: SessionManager
    private lateinit var recyclerView: RecyclerView
    private lateinit var tvEmpty: TextView
    private var selectedTab = "plant"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reports)
        reportDao = ReportDao(this)
        session = SessionManager(this)
        recyclerView = findViewById(R.id.recyclerView)
        tvEmpty = findViewById(R.id.tvEmpty)
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        val btnPlant = findViewById<MaterialButton>(R.id.btnPlantReports)
        val btnSoil = findViewById<MaterialButton>(R.id.btnSoilReports)
        val btnHistory = findViewById<MaterialButton>(R.id.btnHistory)
        val btnDelete = findViewById<MaterialButton>(R.id.btnDeleteReports)

        btnPlant.setOnClickListener {
            selectedTab = "plant"
            updateTabs(btnPlant, btnSoil, btnHistory)
            btnDelete.visibility = View.VISIBLE
            btnDelete.setText(R.string.delete_reports)
            showPlantReports()
        }
        btnSoil.setOnClickListener {
            selectedTab = "soil"
            updateTabs(btnSoil, btnPlant, btnHistory)
            btnDelete.visibility = View.VISIBLE
            btnDelete.setText(R.string.delete_reports)
            showSoilReports()
        }
        btnHistory.setOnClickListener {
            selectedTab = "history"
            updateTabs(btnHistory, btnPlant, btnSoil)
            btnDelete.visibility = View.VISIBLE
            btnDelete.setText(R.string.delete_history)
            showHistory()
        }

        btnDelete.setOnClickListener {
            if (selectedTab == "history") {
                confirmDeleteHistory()
                return@setOnClickListener
            }

            val typeName = if (selectedTab == "plant") getString(R.string.plant_reports) else getString(R.string.soil_reports)
            MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.delete_reports_title))
                .setMessage(getString(R.string.delete_reports_message, typeName))
                .setNegativeButton(getString(R.string.cancel), null)
                .setPositiveButton(getString(R.string.delete_reports)) { _, _ ->
                    val deleted = if (selectedTab == "plant") {
                        reportDao.getPlantReports(session.getUserId()).forEach { File(it.imagePath).takeIf { file -> file.exists() }?.delete() }
                        reportDao.deleteAllPlantReports(session.getUserId())
                    } else {
                        reportDao.getSoilReports(session.getUserId()).forEach { File(it.imagePath).takeIf { file -> file.exists() }?.delete() }
                        reportDao.deleteAllSoilReports(session.getUserId())
                    }
                    Toast.makeText(this, getString(R.string.reports_deleted_count, deleted), Toast.LENGTH_SHORT).show()
                    if (selectedTab == "plant") showPlantReports() else showSoilReports()
                }.show()
        }

        val openTab = intent.getStringExtra("tab")
        if (openTab == "history") btnHistory.performClick() else btnPlant.performClick()
    }

    private fun updateTabs(selected: MaterialButton, other1: MaterialButton, other2: MaterialButton) {
        listOf(selected, other1, other2).forEach { b ->
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.card_bg))
            b.strokeColor = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary))
            b.setTextColor(ContextCompat.getColor(this, R.color.primary))
        }
        selected.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary))
        selected.setTextColor(ContextCompat.getColor(this, R.color.text_on_primary))
    }

    private fun showPlantReports() {
        val reports = reportDao.getPlantReports(session.getUserId())
        if (reports.isEmpty()) showEmpty(getString(R.string.no_reports)) else {
            tvEmpty.visibility = View.GONE; recyclerView.visibility = View.VISIBLE; recyclerView.adapter = PlantReportAdapter(reports)
        }
    }

    private fun showSoilReports() {
        val reports = reportDao.getSoilReports(session.getUserId())
        if (reports.isEmpty()) showEmpty(getString(R.string.no_reports)) else {
            tvEmpty.visibility = View.GONE; recyclerView.visibility = View.VISIBLE; recyclerView.adapter = SoilReportAdapter(reports)
        }
    }

    private fun showHistory() {
        val items = reportDao.getHistory(session.getUserId())
        if (items.isEmpty()) showEmpty(getString(R.string.no_history)) else {
            tvEmpty.visibility = View.GONE; recyclerView.visibility = View.VISIBLE; recyclerView.adapter = HistoryAdapter(items)
        }
    }

    private fun showEmpty(message: String) {
        tvEmpty.visibility = View.VISIBLE; tvEmpty.text = message; recyclerView.visibility = View.GONE
    }

    private fun confirmDeleteHistory() {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.delete_history_title))
            .setMessage(getString(R.string.delete_history_message))
            .setNegativeButton(getString(R.string.cancel), null)
            .setPositiveButton(getString(R.string.delete_history)) { _, _ ->
                val deleted = reportDao.deleteHistory(session.getUserId())
                Toast.makeText(this, "${getString(R.string.history_deleted)}: $deleted", Toast.LENGTH_SHORT).show()
                showHistory()
            }
            .show()
    }

    private fun confirmDeleteReport(onDelete: () -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.delete_report_title))
            .setMessage(getString(R.string.delete_report_message))
            .setNegativeButton(getString(R.string.cancel), null)
            .setPositiveButton(getString(R.string.delete_report)) { _, _ -> onDelete() }
            .show()
    }

    override fun onResume() {
        super.onResume()
        when (selectedTab) {
            "soil" -> showSoilReports()
            "history" -> showHistory()
            else -> showPlantReports()
        }
    }

    inner class PlantReportAdapter(private val reports: List<PlantReport>) : RecyclerView.Adapter<PlantReportAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val ivImage: ImageView = view.findViewById(R.id.ivReportImage)
            val tvTitle: TextView = view.findViewById(R.id.tvTitle)
            val tvSubtitle: TextView = view.findViewById(R.id.tvSubtitle)
            val tvDate: TextView = view.findViewById(R.id.tvDate)
            val btnDelete: ImageButton = view.findViewById(R.id.btnDeleteReport)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_report, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val report = reports[position]
            holder.tvTitle.text = "🌱 ${report.plantName}"
            holder.tvSubtitle.text = report.diseaseName
            holder.tvDate.text = ImageUtils.formatDate(report.date)
            if (report.imagePath.isNotEmpty() && File(report.imagePath).exists()) holder.ivImage.setImageBitmap(BitmapFactory.decodeFile(report.imagePath)) else holder.ivImage.setImageResource(R.drawable.ic_plant)
            holder.btnDelete.setOnClickListener { confirmDeleteReport { File(report.imagePath).takeIf { it.exists() }?.delete(); reportDao.deletePlantReport(session.getUserId(), report.reportId); showPlantReports() } }
            holder.itemView.setOnClickListener {
                val message = "Disease: ${report.diseaseName}\n\nDescription:\n${report.diseaseDescription}\n\nCause:\n${report.cause}\n\nTreatment:\n${report.treatment}\n\nPrevention:\n${report.prevention}"
                MaterialAlertDialogBuilder(this@ReportsActivity)
                    .setTitle("🌱 ${report.plantName} Analysis")
                    .setMessage(message)
                    .setPositiveButton(getString(R.string.close), null)
                    .setNeutralButton("Download PDF") { _, _ -> PdfUtils.exportPlantReport(this@ReportsActivity, report) }
                    .show()
            }
        }
        override fun getItemCount() = reports.size
    }

    inner class SoilReportAdapter(private val reports: List<SoilReport>) : RecyclerView.Adapter<SoilReportAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val ivImage: ImageView = view.findViewById(R.id.ivReportImage)
            val tvTitle: TextView = view.findViewById(R.id.tvTitle)
            val tvSubtitle: TextView = view.findViewById(R.id.tvSubtitle)
            val tvDate: TextView = view.findViewById(R.id.tvDate)
            val btnDelete: ImageButton = view.findViewById(R.id.btnDeleteReport)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_report, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val report = reports[position]
            holder.tvTitle.text = "🏔️ ${report.soilType}"
            holder.tvSubtitle.text = report.recommendation.take(50)
            holder.tvDate.text = ImageUtils.formatDate(report.date)
            if (report.imagePath.isNotEmpty() && File(report.imagePath).exists()) holder.ivImage.setImageBitmap(BitmapFactory.decodeFile(report.imagePath)) else holder.ivImage.setImageResource(R.drawable.ic_soil)
            holder.btnDelete.setOnClickListener { confirmDeleteReport { File(report.imagePath).takeIf { it.exists() }?.delete(); reportDao.deleteSoilReport(session.getUserId(), report.reportId); showSoilReports() } }
            holder.itemView.setOnClickListener {
                val message = "Status: ${report.nutrientStatus}\n\nRecommendations:\n${report.recommendation}\n\nSuitable Crops:\n${report.suitableCrops}"
                MaterialAlertDialogBuilder(this@ReportsActivity)
                    .setTitle("🏔️ ${report.soilType}")
                    .setMessage(message)
                    .setPositiveButton(getString(R.string.close), null)
                    .setNeutralButton("Download PDF") { _, _ -> PdfUtils.exportSoilReport(this@ReportsActivity, report) }
                    .show()
            }
        }
        override fun getItemCount() = reports.size
    }

    inner class HistoryAdapter(private val items: List<HistoryItem>) : RecyclerView.Adapter<HistoryAdapter.VH>() {
        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val ivImage: ImageView = view.findViewById(R.id.ivReportImage)
            val tvTitle: TextView = view.findViewById(R.id.tvTitle)
            val tvSubtitle: TextView = view.findViewById(R.id.tvSubtitle)
            val tvDate: TextView = view.findViewById(R.id.tvDate)
            val btnDelete: ImageButton = view.findViewById(R.id.btnDeleteReport)
        }
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_report, parent, false))
        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.tvTitle.text = item.summary
            holder.tvSubtitle.text = "Type: ${item.reportType.replace("_", " ").uppercase()}"
            holder.tvDate.text = ImageUtils.formatDate(item.timestamp)
            holder.btnDelete.visibility = View.GONE
            holder.ivImage.setImageResource(when (item.reportType) { "plant" -> R.drawable.ic_plant; "soil_image" -> R.drawable.ic_soil; else -> R.drawable.ic_nutrient })
        }
        override fun getItemCount() = items.size
    }
}
