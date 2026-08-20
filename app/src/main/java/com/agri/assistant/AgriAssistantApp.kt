package com.agri.assistant

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AgriAssistantApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Initialize PDFBox for PDF text extraction.
        PDFBoxResourceLoader.init(this)

        // Apply the user's saved theme preference globally.
        val prefs = getSharedPreferences(
            "theme_preferences",
            MODE_PRIVATE
        )

        if (prefs.contains("dark_mode")) {
            val isDark = prefs.getBoolean("dark_mode", false)

            AppCompatDelegate.setDefaultNightMode(
                if (isDark) {
                    AppCompatDelegate.MODE_NIGHT_YES
                } else {
                    AppCompatDelegate.MODE_NIGHT_NO
                }
            )
        } else {
            // First launch: use light mode.
            AppCompatDelegate.setDefaultNightMode(
                AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }
}