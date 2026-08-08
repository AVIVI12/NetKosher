package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { PrefsManager(requireContext()) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        binding.btnBack.setOnClickListener {
            (activity as? MainActivity)?.showBrowser()
        }

        binding.switchDesktopMode.isChecked = prefs.desktopMode
        binding.switchDesktopMode.setOnCheckedChangeListener { _, checked ->
            prefs.desktopMode = checked
        }

        binding.switchPrivateMode.isChecked = prefs.privateMode
        binding.switchPrivateMode.setOnCheckedChangeListener { _, checked ->
            prefs.privateMode = checked
        }

        binding.switchTlsOptIn.isChecked = prefs.tlsInspectionOptIn
        binding.switchTlsOptIn.setOnCheckedChangeListener { _, checked ->
            prefs.tlsInspectionOptIn = checked
        }

        binding.rowLanguage.setOnClickListener {
            (activity as? MainActivity)?.showLanguageSettings()
        }
        binding.rowHistory.setOnClickListener {
            (activity as? MainActivity)?.showHistory()
        }
        binding.rowDownloads.setOnClickListener {
            (activity as? MainActivity)?.showDownloads()
        }
        binding.rowAbout.setOnClickListener {
            (activity as? MainActivity)?.showAbout()
        }
        binding.rowPrivacy.setOnClickListener {
            (activity as? MainActivity)?.showPrivacyPolicy()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
