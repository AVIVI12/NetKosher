package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.netkosher.R
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentAboutBinding

class AboutFragment : Fragment() {

    private var _binding: FragmentAboutBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { PrefsManager(requireContext()) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAboutBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        binding.btnBack.setOnClickListener {
            (activity as? MainActivity)?.showBrowser()
        }

        binding.tvVersion.text = getString(R.string.version_format, "1.0.0")
        binding.tvDescription.text = getString(R.string.about_description)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
