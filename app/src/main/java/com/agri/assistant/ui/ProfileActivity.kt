package com.agri.assistant.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.agri.assistant.R
import com.agri.assistant.db.UserDao
import com.agri.assistant.model.User
import com.agri.assistant.utils.SessionManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import java.io.File

class ProfileActivity : AppCompatActivity() {

    companion object {
        private const val THEME_PREFS = "theme_preferences"
        private const val KEY_DARK_MODE = "dark_mode"
    }

    private lateinit var session: SessionManager
    private lateinit var userDao: UserDao
    private lateinit var ivProfilePhoto: ImageView

    private val photoPicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                saveProfilePhoto(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        session = SessionManager(this)
        userDao = UserDao(this)
        ivProfilePhoto = findViewById(R.id.ivProfilePhoto)

        // Load profile information.
        loadProfilePhoto()

        findViewById<TextView>(R.id.tvProfileName).text =
            session.getUserName()

        val etName =
            findViewById<TextInputEditText>(R.id.etName)

        val etPhone =
            findViewById<TextInputEditText>(R.id.etPhone)

        val etLocation =
            findViewById<TextInputEditText>(R.id.etLocation)

        etName.setText(session.getUserName())
        etPhone.setText(session.getUserPhone())
        etLocation.setText(session.getUserLocation())

        // Back button.
        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        // Change profile photo.
        findViewById<ImageButton>(R.id.btnChangePhoto).setOnClickListener {
            photoPicker.launch("image/*")
        }

        // Language and theme.
        setupLanguageSelector()
        setupThemeSelector()

        // Save profile.
        findViewById<MaterialButton>(R.id.btnSave).setOnClickListener {

            val name = etName.text?.toString()?.trim().orEmpty()
            val location = etLocation.text?.toString()?.trim().orEmpty()

            if (name.isEmpty() || location.isEmpty()) {

                Toast.makeText(
                    this,
                    getString(R.string.fill_all_fields),
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            val user = User(
                session.getUserId(),
                name,
                session.getUserPhone(),
                location,
                ""
            )

            userDao.updateUser(user)

            session.updateName(name)
            session.updateLocation(location)

            findViewById<TextView>(R.id.tvProfileName).text = name

            Toast.makeText(
                this,
                getString(R.string.profile_updated),
                Toast.LENGTH_SHORT
            ).show()
        }

        // Logout.
        findViewById<MaterialButton>(R.id.btnLogout).setOnClickListener {

            AlertDialog.Builder(this)
                .setTitle(getString(R.string.logout))
                .setMessage(getString(R.string.logout_confirm))
                .setPositiveButton(getString(R.string.yes)) { _, _ ->

                    session.logout()

                    val intent =
                        Intent(this, LoginActivity::class.java)

                    intent.flags =
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK

                    startActivity(intent)
                    finish()
                }
                .setNegativeButton(
                    getString(R.string.no),
                    null
                )
                .show()
        }
    }

    /**
     * Light / Dark mode selector.
     */
    private fun setupThemeSelector() {

        val switchDarkMode =
            findViewById<SwitchMaterial>(R.id.switchDarkMode)

        val tvThemeMode =
            findViewById<TextView>(R.id.tvThemeMode)

        val prefs =
            getSharedPreferences(THEME_PREFS, MODE_PRIVATE)

        val isDark =
            prefs.getBoolean(KEY_DARK_MODE, false)

        // Prevent the listener from firing during initialization.
        switchDarkMode.setOnCheckedChangeListener(null)

        switchDarkMode.isChecked = isDark

        tvThemeMode.setText(
            if (isDark) {
                R.string.dark_mode
            } else {
                R.string.light_mode
            }
        )

        switchDarkMode.setOnCheckedChangeListener { _, enabled ->

            prefs.edit()
                .putBoolean(KEY_DARK_MODE, enabled)
                .apply()

            tvThemeMode.setText(
                if (enabled) {
                    R.string.dark_mode
                } else {
                    R.string.light_mode
                }
            )

            AppCompatDelegate.setDefaultNightMode(
                if (enabled) {
                    AppCompatDelegate.MODE_NIGHT_YES
                } else {
                    AppCompatDelegate.MODE_NIGHT_NO
                }
            )
        }
    }

    /**
     * Language selector.
     *
     * IMPORTANT:
     * This requires activity_profile.xml to contain:
     * @+id/languageDropdown
     */
    private fun setupLanguageSelector() {

        val languages = arrayOf(
            "English",
            "Hindi (हिंदी)",
            "Kannada (ಕನ್ನಡ)",
            "Marathi (मराठी)",
            "Tamil (தமிழ்)",
            "Telugu (తెలుగు)"
        )

        val codes = arrayOf(
            "en",
            "hi",
            "kn",
            "mr",
            "ta",
            "te"
        )

        val languageDropdown =
            findViewById<AutoCompleteTextView>(
                R.id.actvLanguage
            )

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            languages
        )

        languageDropdown.setAdapter(adapter)

        val currentLanguage =
            AppCompatDelegate
                .getApplicationLocales()
                .get(0)
                ?.language
                ?: "en"

        val currentIndex =
            codes.indexOf(currentLanguage)

        if (currentIndex >= 0) {
            languageDropdown.setText(
                languages[currentIndex],
                false
            )
        }

        languageDropdown.setOnItemClickListener { _, _, position, _ ->

            val code = codes[position]

            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(code)
            )
        }
    }

    /**
     * Load saved profile photo.
     */
    private fun loadProfilePhoto() {

        val photoFile =
            File(filesDir, "profile_photo.jpg")

        if (photoFile.exists()) {

            ivProfilePhoto.setImageURI(
                Uri.fromFile(photoFile)
            )
        }
    }

    /**
     * Save selected profile photo.
     */
    private fun saveProfilePhoto(uri: Uri) {

        try {

            contentResolver.openInputStream(uri)?.use { input ->

                val photoFile =
                    File(filesDir, "profile_photo.jpg")

                photoFile.outputStream().use { output ->
                    input.copyTo(output)
                }

                ivProfilePhoto.setImageURI(
                    Uri.fromFile(photoFile)
                )

                Toast.makeText(
                    this,
                    getString(R.string.profile_photo_updated),
                    Toast.LENGTH_SHORT
                ).show()
            }

        } catch (e: Exception) {

            Toast.makeText(
                this,
                getString(R.string.profile_photo_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}