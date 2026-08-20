package com.agri.assistant.db

import android.content.ContentValues
import android.content.Context
import com.agri.assistant.model.HistoryItem
import com.agri.assistant.model.PlantReport
import com.agri.assistant.model.SoilReport

class ReportDao(context: Context) {

    private val dbHelper = DatabaseHelper.getInstance(context)

    // ───── Plant Reports ─────

    fun insertPlantReport(report: PlantReport): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_PLANT_USER_ID, report.userId)
            put(DatabaseHelper.COL_PLANT_IMAGE_PATH, report.imagePath)
            put(DatabaseHelper.COL_PLANT_NAME, report.plantName)
            put(DatabaseHelper.COL_DISEASE_NAME, report.diseaseName)
            put(DatabaseHelper.COL_DISEASE_DESC, report.diseaseDescription)
            put(DatabaseHelper.COL_DISEASE_CAUSE, report.cause)
            put(DatabaseHelper.COL_TREATMENT, report.treatment)
            put(DatabaseHelper.COL_PREVENTION, report.prevention)
            put(DatabaseHelper.COL_PLANT_DATE, report.date)
        }
        return db.insert(DatabaseHelper.TABLE_PLANT_REPORTS, null, values)
    }

    fun getPlantReports(userId: Long): List<PlantReport> {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_PLANT_REPORTS,
            null,
            "${DatabaseHelper.COL_PLANT_USER_ID} = ?",
            arrayOf(userId.toString()),
            null, null,
            "${DatabaseHelper.COL_PLANT_DATE} DESC"
        )
        val reports = mutableListOf<PlantReport>()
        while (cursor.moveToNext()) {
            reports.add(
                PlantReport(
                    reportId = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PLANT_REPORT_ID)),
                    userId = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PLANT_USER_ID)),
                    imagePath = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PLANT_IMAGE_PATH)),
                    plantName = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PLANT_NAME)),
                    diseaseName = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DISEASE_NAME)),
                    diseaseDescription = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DISEASE_DESC)) ?: "",
                    cause = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_DISEASE_CAUSE)) ?: "",
                    treatment = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_TREATMENT)),
                    prevention = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PREVENTION)) ?: "",
                    date = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_PLANT_DATE))
                )
            )
        }
        cursor.close()
        return reports
    }

    // ───── Soil Reports ─────

    fun insertSoilReport(report: SoilReport): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_SOIL_USER_ID, report.userId)
            put(DatabaseHelper.COL_SOIL_IMAGE_PATH, report.imagePath)
            put(DatabaseHelper.COL_SOIL_TYPE, report.soilType)
            put(DatabaseHelper.COL_NUTRIENT_STATUS, report.nutrientStatus)
            put(DatabaseHelper.COL_RECOMMENDATION, report.recommendation)
            put(DatabaseHelper.COL_SUITABLE_CROPS, report.suitableCrops)
            put(DatabaseHelper.COL_SOIL_DATE, report.date)
        }
        return db.insert(DatabaseHelper.TABLE_SOIL_REPORTS, null, values)
    }

    fun getSoilReports(userId: Long): List<SoilReport> {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_SOIL_REPORTS,
            null,
            "${DatabaseHelper.COL_SOIL_USER_ID} = ?",
            arrayOf(userId.toString()),
            null, null,
            "${DatabaseHelper.COL_SOIL_DATE} DESC"
        )
        val reports = mutableListOf<SoilReport>()
        while (cursor.moveToNext()) {
            reports.add(
                SoilReport(
                    reportId = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SOIL_REPORT_ID)),
                    userId = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SOIL_USER_ID)),
                    imagePath = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SOIL_IMAGE_PATH)) ?: "",
                    soilType = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SOIL_TYPE)),
                    nutrientStatus = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_NUTRIENT_STATUS)) ?: "",
                    recommendation = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_RECOMMENDATION)),
                    suitableCrops = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SUITABLE_CROPS)) ?: "",
                    date = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SOIL_DATE))
                )
            )
        }
        cursor.close()
        return reports
    }

    fun deletePlantReport(userId: Long, reportId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(
            DatabaseHelper.TABLE_PLANT_REPORTS,
            "${DatabaseHelper.COL_PLANT_USER_ID} = ? AND ${DatabaseHelper.COL_PLANT_REPORT_ID} = ?",
            arrayOf(userId.toString(), reportId.toString())
        )
    }

    fun deleteSoilReport(userId: Long, reportId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(
            DatabaseHelper.TABLE_SOIL_REPORTS,
            "${DatabaseHelper.COL_SOIL_USER_ID} = ? AND ${DatabaseHelper.COL_SOIL_REPORT_ID} = ?",
            arrayOf(userId.toString(), reportId.toString())
        )
    }

    fun deleteAllPlantReports(userId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(DatabaseHelper.TABLE_PLANT_REPORTS, "${DatabaseHelper.COL_PLANT_USER_ID} = ?", arrayOf(userId.toString()))
    }

    fun deleteAllSoilReports(userId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(DatabaseHelper.TABLE_SOIL_REPORTS, "${DatabaseHelper.COL_SOIL_USER_ID} = ?", arrayOf(userId.toString()))
    }

    // ───── History ─────

    fun insertHistory(item: HistoryItem): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(DatabaseHelper.COL_HISTORY_USER_ID, item.userId)
            put(DatabaseHelper.COL_REPORT_TYPE, item.reportType)
            put(DatabaseHelper.COL_REPORT_REFERENCE, item.reportId)
            put(DatabaseHelper.COL_SUMMARY, item.summary)
            put(DatabaseHelper.COL_TIMESTAMP, item.timestamp)
        }
        return db.insert(DatabaseHelper.TABLE_HISTORY, null, values)
    }

    /** Deletes only history entries for this user. Saved plant/soil reports remain intact. */
    fun deleteHistory(userId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(
            DatabaseHelper.TABLE_HISTORY,
            "${DatabaseHelper.COL_HISTORY_USER_ID} = ?",
            arrayOf(userId.toString())
        )
    }

    fun getHistory(userId: Long): List<HistoryItem> {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            DatabaseHelper.TABLE_HISTORY,
            null,
            "${DatabaseHelper.COL_HISTORY_USER_ID} = ?",
            arrayOf(userId.toString()),
            null, null,
            "${DatabaseHelper.COL_TIMESTAMP} DESC"
        )
        val items = mutableListOf<HistoryItem>()
        while (cursor.moveToNext()) {
            items.add(
                HistoryItem(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_HISTORY_ID)),
                    userId = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_HISTORY_USER_ID)),
                    reportType = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_REPORT_TYPE)),
                    reportId = cursor.getLong(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_REPORT_REFERENCE)),
                    summary = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_SUMMARY)),
                    timestamp = cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COL_TIMESTAMP))
                )
            )
        }
        cursor.close()
        return items
    }
}
