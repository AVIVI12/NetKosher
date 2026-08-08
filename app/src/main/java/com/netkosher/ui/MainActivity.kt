package com.netkosher.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.netkosher.R
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val prefs by lazy { PrefsManager(this) }

    override fun attachBaseContext(newBase: android.content.Context) {
        val prefs = PrefsManager(newBase)
        super.attachBaseContext(LocaleManager.wrap(newBase, prefs.language))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyLayoutDirection()

        if (savedInstanceState == null) {
            val incomingUrl = intent?.dataString
            if (incomingUrl != null && prefs.onboardingCompleted) {
                intent.data = null
                pendingExternalUrl = incomingUrl
            }
            navigateToInitialScreen()
        } else {
            intent?.data = null
        }
    }

    private var pendingExternalUrl: String? = null

    fun consumePendingExternalUrl(): String? {
        val url = pendingExternalUrl
        pendingExternalUrl = null
        return url
    }

    private fun applyLayoutDirection() {
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection =
            if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        val url = intent?.dataString
        if (url != null && prefs.onboardingCompleted) {
            intent.data = null
            pendingExternalUrl = url
            showBrowser()
        }
    }

    private fun navigateToInitialScreen() {
        if (!prefs.onboardingCompleted) {
            showOnboarding()
        } else {
            showBrowser()
        }
    }

    fun showOnboarding() {
        replaceFragment(OnboardingFragment())
    }

    fun showBrowser(url: String? = null) {
        val targetUrl = url ?: pendingExternalUrl ?: prefs.homepage
        pendingExternalUrl = null
        replaceFragment(BrowserFragment.newInstance(targetUrl))
    }

    fun showBlockedScreen(originalUrl: String) {
        replaceFragment(BlockedFragment.newInstance(originalUrl))
    }

    fun showSettings() {
        replaceFragment(SettingsFragment())
    }

    fun showLanguageSettings() {
        replaceFragment(LanguageSettingsFragment())
    }

    fun showHistory() {
        replaceFragment(HistoryFragment())
    }

    fun showDownloads() {
        replaceFragment(DownloadsFragment())
    }

    fun showAbout() {
        replaceFragment(AboutFragment())
    }

    fun showTabs() {
        replaceFragment(TabsFragment())
    }

    fun showPrivacyPolicy() {
        replaceFragment(PrivacyPolicyFragment())
    }

    private fun replaceFragment(fragment: Fragment) {
        supportFragmentManager
            .beginTransaction()
            .setCustomAnimations(
                android.R.anim.fade_in,
                android.R.anim.fade_out,
                android.R.anim.fade_in,
                android.R.anim.fade_out
            )
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    /**
     * Recreate the activity to fully apply a language change.
     * The new locale is picked up in attachBaseContext.
     */
    fun applyLanguageChange() {
        recreate()
    }
}
