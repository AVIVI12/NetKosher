package com.netkosher.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.netkosher.R
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentOnboardingBinding

class OnboardingFragment : Fragment() {

    private var _binding: FragmentOnboardingBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { PrefsManager(requireContext()) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOnboardingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val steps = listOf(
            OnboardingStepWelcome(),
            OnboardingStepTerms(),
            OnboardingStepLanguage(),
            OnboardingStepDefaultApp(),
            OnboardingStepDone()
        )

        val pagerAdapter = OnboardingPagerAdapter(this, steps)
        binding.viewPager.adapter = pagerAdapter
        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateIndicator(position, steps.size)
                binding.btnNext.text = if (position == steps.size - 1) {
                    getString(R.string.finish)
                } else {
                    getString(R.string.next)
                }
                binding.btnBack.visibility = if (position == 0) View.GONE else View.VISIBLE
                binding.btnNext.visibility = if (position == steps.size - 1) View.VISIBLE else View.VISIBLE
            }
        })

        binding.btnNext.setOnClickListener {
            val current = binding.viewPager.currentItem
            if (current < steps.size - 1) {
                binding.viewPager.currentItem = current + 1
            } else {
                completeOnboarding()
            }
        }

        binding.btnBack.setOnClickListener {
            if (binding.viewPager.currentItem > 0) {
                binding.viewPager.currentItem = binding.viewPager.currentItem - 1
            }
        }
    }

    fun goToNextStep() {
        val current = binding.viewPager.currentItem
        if (current < (binding.viewPager.adapter?.itemCount ?: 1) - 1) {
            binding.viewPager.currentItem = current + 1
        }
    }

    fun onDefaultBrowserSet(success: Boolean) {
        goToNextStep()
    }

    private fun updateIndicator(position: Int, total: Int) {
        binding.indicatorContainer.removeAllViews()
        for (i in 0 until total) {
            val dot = View(requireContext())
            val size = resources.getDimensionPixelSize(R.dimen.indicator_dot_size)
            val margin = resources.getDimensionPixelSize(R.dimen.indicator_dot_margin)
            val params = android.widget.LinearLayout.LayoutParams(size, size).apply {
                setMargins(margin, 0, margin, 0)
            }
            dot.layoutParams = params
            dot.background = if (i == position) {
                requireContext().getDrawable(R.drawable.indicator_active)
            } else {
                requireContext().getDrawable(R.drawable.indicator_inactive)
            }
            binding.indicatorContainer.addView(dot)
        }
    }

    private fun completeOnboarding() {
        prefs.onboardingCompleted = true
        prefs.privacyPolicyAccepted = true
        // Apply language change (recreate activity) so resources are reloaded in the chosen language
        (activity as? MainActivity)?.applyLanguageChange()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class OnboardingPagerAdapter(
    fragment: Fragment,
    private val steps: List<Fragment>
) : FragmentStateAdapter(fragment) {
    override fun getItemCount(): Int = steps.size
    override fun createFragment(position: Int): Fragment = steps[position]
}
