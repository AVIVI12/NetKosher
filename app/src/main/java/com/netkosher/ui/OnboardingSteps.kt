package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.fragment.app.Fragment
import com.netkosher.R

// --- Step 1: Welcome ---
class OnboardingStepWelcome : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.onboarding_step_welcome, container, false)
}

// --- Step 2: Terms ---
class OnboardingStepTerms : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.onboarding_step_terms, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val checkbox = view.findViewById<android.widget.CheckBox>(R.id.checkboxTerms)
        val btnAccept = view.findViewById<Button>(R.id.btnAcceptTerms)

        checkbox.setOnCheckedChangeListener { _, isChecked ->
            btnAccept.isEnabled = isChecked
        }

        btnAccept.setOnClickListener {
            (parentFragment as? OnboardingFragment)?.goToNextStep()
        }
    }
}

// --- Step 3: Language ---
class OnboardingStepLanguage : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.onboarding_step_language, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val prefs = com.netkosher.data.PrefsManager(requireContext())
        val rg = view.findViewById<android.widget.RadioGroup>(R.id.languageGroup)
        when (prefs.language) {
            com.netkosher.data.LocaleManager.LANG_HEBREW -> rg.check(R.id.rbHebrew)
            com.netkosher.data.LocaleManager.LANG_YIDDISH -> rg.check(R.id.rbYiddish)
            com.netkosher.data.LocaleManager.LANG_ENGLISH -> rg.check(R.id.rbEnglish)
        }
        rg.setOnCheckedChangeListener { _, checkedId ->
            val lang = when (checkedId) {
                R.id.rbHebrew -> com.netkosher.data.LocaleManager.LANG_HEBREW
                R.id.rbYiddish -> com.netkosher.data.LocaleManager.LANG_YIDDISH
                R.id.rbEnglish -> com.netkosher.data.LocaleManager.LANG_ENGLISH
                else -> com.netkosher.data.LocaleManager.LANG_HEBREW
            }
            prefs.language = lang
        }
    }
}

// --- Step 4: Set as default ---
class OnboardingStepDefaultApp : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.onboarding_step_default, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.btnSetDefault).setOnClickListener {
            requestDefaultBrowserRole()
        }
    }

    private fun requestDefaultBrowserRole() {
        val roleManager = requireContext().getSystemService(android.app.role.RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)) {
            val intent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER)
            startActivityForResult(intent, 100)
        } else {
            // Fallback to system settings
            val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            startActivity(intent)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100) {
            (parentFragment as? OnboardingFragment)?.onDefaultBrowserSet(resultCode == android.app.Activity.RESULT_OK)
        }
    }
}

// --- Step 5: Done ---
class OnboardingStepDone : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.onboarding_step_done, container, false)
}
