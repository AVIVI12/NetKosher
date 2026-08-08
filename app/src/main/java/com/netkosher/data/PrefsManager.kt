package com.netkosher.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Wrapper around SharedPreferences with encrypted storage for sensitive values
 * and plain storage for non-sensitive UI state.
 */
class PrefsManager(context: Context) {

    private val plainPrefs: SharedPreferences =
        context.getSharedPreferences("netkosher_prefs", Context.MODE_PRIVATE)

    private val securePrefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "netkosher_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        // Fallback to plain prefs on devices where EncryptedSharedPreferences fails
        Log.w("PrefsManager", "EncryptedSharedPreferences unavailable, falling back to plain SharedPreferences: ${e.message}")
        plainPrefs
    }

    // --- Onboarding ---
    var onboardingCompleted: Boolean
        get() = plainPrefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = plainPrefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    // --- Language ---
    var language: String
        get() = plainPrefs.getString(KEY_LANGUAGE, "he") ?: "he"
        set(value) = plainPrefs.edit().putString(KEY_LANGUAGE, value).apply()

    // --- Browser ---
    var desktopMode: Boolean
        get() = plainPrefs.getBoolean(KEY_DESKTOP_MODE, false)
        set(value) = plainPrefs.edit().putBoolean(KEY_DESKTOP_MODE, value).apply()

    var privateMode: Boolean
        get() = plainPrefs.getBoolean(KEY_PRIVATE_MODE, false)
        set(value) = plainPrefs.edit().putBoolean(KEY_PRIVATE_MODE, value).apply()

    var homepage: String
        get() = plainPrefs.getString(KEY_HOMEPAGE, "https://www.google.com") ?: "https://www.google.com"
        set(value) = plainPrefs.edit().putString(KEY_HOMEPAGE, value).apply()

    // --- Privacy opt-in ---
    var tlsInspectionOptIn: Boolean
        get() = securePrefs.getBoolean(KEY_TLS_OPT_IN, false)
        set(value) = securePrefs.edit().putBoolean(KEY_TLS_OPT_IN, value).apply()

    var privacyPolicyAccepted: Boolean
        get() = plainPrefs.getBoolean(KEY_PRIVACY_ACCEPTED, false)
        set(value) = plainPrefs.edit().putBoolean(KEY_PRIVACY_ACCEPTED, value).apply()

    // --- Blocked screen retry count ---
    var lastBlockedUrl: String?
        get() = plainPrefs.getString(KEY_LAST_BLOCKED_URL, null)
        set(value) = plainPrefs.edit().putString(KEY_LAST_BLOCKED_URL, value).apply()

    fun isSecureStorageAvailable(): Boolean = securePrefs !== plainPrefs

    companion object {
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_DESKTOP_MODE = "desktop_mode"
        private const val KEY_PRIVATE_MODE = "private_mode"
        private const val KEY_HOMEPAGE = "homepage"
        private const val KEY_TLS_OPT_IN = "tls_inspection_opt_in"
        private const val KEY_PRIVACY_ACCEPTED = "privacy_accepted"
        private const val KEY_LAST_BLOCKED_URL = "last_blocked_url"
    }
}
