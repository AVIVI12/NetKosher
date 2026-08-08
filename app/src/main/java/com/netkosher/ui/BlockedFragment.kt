package com.netkosher.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.netkosher.NetKosherApp
import com.netkosher.R
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.databinding.FragmentBlockedBinding
import com.netkosher.netfree.NetFreeConnectionChecker
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BlockedFragment : Fragment() {

    private var _binding: FragmentBlockedBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { (requireActivity().application as NetKosherApp).prefs }
    private var originalUrl: String = ""

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var retryRunnable: Runnable? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBlockedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        originalUrl = arguments?.getString(ARG_URL) ?: prefs.homepage

        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        animateShield()

        binding.btnRetry.setOnClickListener {
            binding.progressBar.visibility = View.VISIBLE
            binding.btnRetry.isEnabled = false
            checkConnection()
        }

        binding.btnChangeLanguage.setOnClickListener {
            (activity as? MainActivity)?.showLanguageSettings()
        }

        registerNetworkCallback()
        binding.progressBar.visibility = View.VISIBLE
        checkConnection()
        startPeriodicRetry()
    }

    private fun animateShield() {
        val scale = AnimationUtils.loadAnimation(requireContext(), android.R.anim.fade_in)
        scale.duration = 600
        binding.shieldIcon.startAnimation(scale)

        val pulse = android.view.animation.ScaleAnimation(
            1f, 1.08f, 1f, 1.08f,
            Animation.RELATIVE_TO_SELF, 0.5f,
            Animation.RELATIVE_TO_SELF, 0.5f
        )
        pulse.duration = 1200
        pulse.repeatMode = Animation.REVERSE
        pulse.repeatCount = Animation.INFINITE
        binding.shieldIcon.startAnimation(pulse)
    }

    private fun startPeriodicRetry() {
        retryRunnable = object : Runnable {
            override fun run() {
                if (_binding == null) return
                checkConnection()
                mainHandler.postDelayed(this, 5000)
            }
        }
        mainHandler.postDelayed(retryRunnable!!, 5000)
    }

    private fun stopPeriodicRetry() {
        retryRunnable?.let { mainHandler.removeCallbacks(it) }
        retryRunnable = null
    }

    private fun registerNetworkCallback() {
        val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { mainHandler.post { checkConnection() } }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    mainHandler.post { checkConnection() }
                }
            }
        }
        networkCallback = callback
        cm.registerNetworkCallback(request, callback)
    }

    private fun unregisterNetworkCallback() {
        val cm = connectivityManager ?: return
        val cb = networkCallback ?: return
        try { cm.unregisterNetworkCallback(cb) } catch (e: Exception) {}
        networkCallback = null
    }

    private fun checkConnection() {
        viewLifecycleOwner.lifecycleScope.launch {
            val checker = NetFreeConnectionChecker(prefs)
            val result = withContext(kotlinx.coroutines.Dispatchers.IO) { checker.check() }
            if (_binding == null) return@launch
            binding.progressBar.visibility = View.GONE
            binding.btnRetry.isEnabled = true
            when (result) {
                is NetFreeConnectionChecker.Result.Allowed -> {
                    stopPeriodicRetry()
                    (activity as? MainActivity)?.showBrowser(originalUrl)
                }
                else -> {}
            }
        }
    }

    override fun onDestroyView() {
        stopPeriodicRetry()
        unregisterNetworkCallback()
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_URL = "url"
        fun newInstance(url: String): BlockedFragment {
            return BlockedFragment().apply {
                arguments = Bundle().apply { putString(ARG_URL, url) }
            }
        }
    }
}
