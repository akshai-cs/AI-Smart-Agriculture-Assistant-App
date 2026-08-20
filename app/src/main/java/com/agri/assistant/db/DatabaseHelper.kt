package com.agri.assistant.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "agri_assistant.db"
        private const val DATABASE_VERSION = 1

        // Users table
        const val TABLE_USERS = "users"
        const val COL_USER_ID = "id"
        const val COL_USER_NAME = "name"
        const val COL_USER_PHONE = "phone"
        const val COL_USER_LOCATION = "location"
        const val COL_USER_PASSWORD = "password"

        // Plant Reports table
        const val TABLE_PLANT_REPORTS = "plant_reports"
        const val COL_PLANT_REPORT_ID = "report_id"
        const val COL_PLANT_USER_ID = "user_id"
        const val COL_PLANT_IMAGE_PATH = "image_path"
        const val COL_PLANT_NAME = "plant_name"
        const val COL_DISEASE_NAME = "disease_name"
        const val COL_DISEASE_DESC = "disease_description"
        const val COL_DISEASE_CAUSE = "cause"
        const val COL_TREATMENT = "treatment"
        const val COL_PREVENTION = "prevention"
        const val COL_PLANT_DATE = "date"

        // Soil Reports table
        const val TABLE_SOIL_REPORTS = "soil_reports"
        const val COL_SOIL_REPORT_ID = "report_id"
        const val COL_SOIL_USER_ID = "user_id"
        const val COL_SOIL_IMAGE_PATH = "image_path"
        const val COL_SOIL_TYPE = "soil_type"
        const val COL_NUTRIENT_STATUS = "nutrient_status"
        const val COL_RECOMMENDATION = "recommendation"
        const val COL_SUITABLE_CROPS = "suitable_crops"
        const val COL_SOIL_DATE = "date"

        // History table
        const val TABLE_HISTORY = "history"
        const val COL_HISTORY_ID = "id"
        const val COL_HISTORY_USER_ID = "user_id"
        const val COL_REPORT_TYPE = "report_type"
        const val COL_REPORT_REFERENCE = "report_reference"
        const val COL_SUMMARY = "summary"
        const val COL_TIMESTAMP = "timestamp"

        @Volatile
        private var instance: DatabaseHelper? = null

        fun getInstance(context: Context): DatabaseHelper {
            return instance ?: synchronized(this) {
                instance ?: DatabaseHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE $TABLE_USERS (
                $COL_USER_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_USER_NAME TEXT NOT NULL,
                $COL_USER_PHONE TEXT NOT NULL UNIQUE,
                $COL_USER_LOCATION TEXT NOT NULL,
                $COL_USER_PASSWORD TEXT NOT NULL
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_PLANT_REPORTS (
                $COL_PLANT_REPORT_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PLANT_USER_ID INTEGER NOT NULL,
                $COL_PLANT_IMAGE_PATH TEXT NOT NULL,
                $COL_PLANT_NAME TEXT NOT NULL,
                $COL_DISEASE_NAME TEXT NOT NULL,
                $COL_DISEASE_DESC TEXT,
                $COL_DISEASE_CAUSE TEXT,
                $COL_TREATMENT TEXT NOT NULL,
                $COL_PREVENTION TEXT,
                $COL_PLANT_DATE TEXT NOT NULL,
                FOREIGN KEY($COL_PLANT_USER_ID) REFERENCES $TABLE_USERS($COL_USER_ID)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_SOIL_REPORTS (
                $COL_SOIL_REPORT_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SOIL_USER_ID INTEGER NOT NULL,
                $COL_SOIL_IMAGE_PATH TEXT,
                $COL_SOIL_TYPE TEXT NOT NULL,
                $COL_NUTRIENT_STATUS TEXT,
                $COL_RECOMMENDATION TEXT NOT NULL,
                $COL_SUITABLE_CROPS TEXT,
                $COL_SOIL_DATE TEXT NOT NULL,
                FOREIGN KEY($COL_SOIL_USER_ID) REFERENCES $TABLE_USERS($COL_USER_ID)
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_HISTORY (
                $COL_HISTORY_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_HISTORY_USER_ID INTEGER NOT NULL,
                $COL_REPORT_TYPE TEXT NOT NULL,
                $COL_REPORT_REFERENCE INTEGER NOT NULL,
                $COL_SUMMARY TEXT NOT NULL,
                $COL_TIMESTAMP TEXT NOT NULL,
                FOREIGN KEY($COL_HISTORY_USER_ID) REFERENCES $TABLE_USERS($COL_USER_ID)
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_HISTORY")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_SOIL_REPORTS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PLANT_REPORTS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_USERS")
        onCreate(db)
    }
}
