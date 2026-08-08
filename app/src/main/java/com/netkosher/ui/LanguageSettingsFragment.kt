package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.netkosher.R
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentLanguageSettingsBinding

class LanguageSettingsFragment : Fragment() {

    private var _binding: FragmentLanguageSettingsBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { PrefsManager(requireContext()) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLanguageSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        when (prefs.language) {
            LocaleManager.LANG_HEBREW -> binding.radioGroup.check(R.id.rbHebrew)
            LocaleManager.LANG_YIDDISH -> binding.radioGroup.check(R.id.rbYiddish)
            LocaleManager.LANG_ENGLISH -> binding.radioGroup.check(R.id.rbEnglish)
        }

        binding.radioGroup.setOnCheckedChangeListener { _, checkedId ->
            val lang = when (checkedId) {
                R.id.rbHebrew -> LocaleManager.LANG_HEBREW
                R.id.rbYiddish -> LocaleManager.LANG_YIDDISH
                R.id.rbEnglish -> LocaleManager.LANG_ENGLISH
                else -> LocaleManager.LANG_HEBREW
            }
            prefs.language = lang
        }

        binding.btnBack.setOnClickListener {
            (activity as? MainActivity)?.applyLanguageChange()
        }

        binding.btnSave.setOnClickListener {
            prefs.language.let { lang ->
                val name = LocaleManager.languageNativeName(lang)
                Toast.makeText(requireContext(), getString(R.string.language_saved, name), Toast.LENGTH_SHORT).show()
            }
            (activity as? MainActivity)?.applyLanguageChange()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
