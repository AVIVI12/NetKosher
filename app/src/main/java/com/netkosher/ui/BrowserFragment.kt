package com.netkosher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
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
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.netkosher.NetKosherApp
import com.netkosher.R
import com.netkosher.data.LocaleManager
import com.netkosher.data.PrefsManager
import com.netkosher.data.TabItem
import com.netkosher.databinding.FragmentBrowserBinding
import com.netkosher.netfree.NetFreeConnectionChecker
import com.netkosher.netfree.NetFreeWebViewClient
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicLong

class BrowserFragment : Fragment() {

    private var _binding: FragmentBrowserBinding? = null
    private val binding get() = _binding!!
    private val prefs by lazy { (requireActivity().application as NetKosherApp).prefs }
    private val repository by lazy { (requireActivity().application as NetKosherApp).repository }

    private var netFreeClient: NetFreeWebViewClient? = null
    private var initialUrl: String? = null

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val tabs = mutableListOf<TabInfo>()
    private var activeTabIndex: Int = 0
    private val tabIdGenerator = AtomicLong(System.currentTimeMillis())

    private data class TabInfo(
        val id: Long,
        var webView: WebView,
        var url: String,
        var title: String = "",
        var favicon: Bitmap? = null
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialUrl = arguments?.getString(ARG_URL) ?: prefs.homepage
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBrowserBinding.inflate(inflater, container, false)
        return binding.root
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val isRtl = LocaleManager.isRtl(prefs.language)
        binding.root.layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        setupNetFreeClient()
        setupToolbar()
        setupBackPressed()
        setupModeIndicator()
        registerNetworkCallback()

        val savedTabs = repository.loadTabs()
        val externalUrl = (activity as? MainActivity)?.consumePendingExternalUrl()
        if (savedTabs.isNotEmpty()) {
            for (tab in savedTabs) {
                createTab(tab.url, tab.title, tab.id)
            }
            val activeId = repository.loadActiveTabId()
            activeTabIndex = tabs.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            if (externalUrl != null) {
                createTab(externalUrl)
                activeTabIndex = tabs.size - 1
            }
            switchToTab(activeTabIndex)
        } else {
            createTab(externalUrl ?: initialUrl ?: prefs.homepage)
            switchToTab(0)
        }

        updateTabCount()
        netFreeClient?.recheckConnection()
    }

    private fun setupNetFreeClient() {
        val client = NetFreeWebViewClient(
            prefs = prefs,
            onBlocked = { showBlockedScreen() },
            onAllowed = { reloadActiveTab() },
            onUrlLoading = { url -> binding.urlBar.setText(url) },
            onPageFinished = { url, title ->
                binding.urlBar.setText(url)
                updateActiveTabInfo(url, title)
                if (!prefs.privateMode && url.isNotEmpty()) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        repository.addHistoryItem(title.ifEmpty { url }, url)
                    }
                }
                persistTabs()
            }
        )
        netFreeClient = client
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        val webView = WebView(requireContext())
        webView.webViewClient = netFreeClient!!
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view === tabs[activeTabIndex].webView) {
                    binding.progressBar.progress = newProgress
                    binding.progressBar.visibility = if (newProgress < 100 && newProgress > 0) View.VISIBLE else View.GONE
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                val idx = tabs.indexOfFirst { it.webView === view }
                if (idx >= 0) {
                    tabs[idx].title = title ?: ""
                    if (idx == activeTabIndex) binding.titleText.text = title ?: ""
                    updateTabCount()
                    persistTabs()
                }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                super.onReceivedIcon(view, icon)
                val idx = tabs.indexOfFirst { it.webView === view }
                if (idx >= 0) {
                    tabs[idx].favicon = icon
                    if (idx == activeTabIndex && icon != null) {
                        binding.faviconImage.setImageBitmap(icon)
                        binding.faviconImage.visibility = View.VISIBLE
                    } else if (idx == activeTabIndex) {
                        binding.faviconImage.visibility = View.GONE
                    }
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val newWebView = WebView(requireContext())
                newWebView.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val url = request?.url?.toString() ?: return false
                        createTab(url)
                        switchToTab(tabs.size - 1)
                        newWebView.destroy()
                        return true
                    }
                }
                val transport = resultMsg?.obj as? android.webkit.WebView.WebViewTransport
                transport?.webView = newWebView
                resultMsg?.sendToTarget()
                return true
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = if (prefs.privateMode) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            allowFileAccess = false
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            if (prefs.desktopMode) {
                userAgentString = userAgentString.replace("Mobile", "eliboM").replace("Android", "diordnA")
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            handleDownload(url, contentDisposition, mimetype)
        }

        return webView
    }

    private fun createTab(url: String, title: String = "", id: Long? = null): TabInfo {
        val tabId = id ?: tabIdGenerator.incrementAndGet()
        val webView = createWebView()
        val tab = TabInfo(id = tabId, webView = webView, url = url, title = title)
        tabs.add(tab)
        if (url.isNotEmpty()) webView.loadUrl(url)
        return tab
    }

    private fun switchToTab(index: Int) {
        if (index < 0 || index >= tabs.size) return
        activeTabIndex = index
        val tab = tabs[index]

        // Remove all WebViews from container, add the active one
        binding.webViewContainer.removeAllViews()
        (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
        binding.webViewContainer.addView(tab.webView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        binding.urlBar.setText(tab.url)
        binding.titleText.text = tab.title
        if (tab.favicon != null) {
            binding.faviconImage.setImageBitmap(tab.favicon)
            binding.faviconImage.visibility = View.VISIBLE
        } else {
            binding.faviconImage.visibility = View.GONE
        }
        binding.btnBack.isEnabled = tab.webView.canGoBack()
        binding.btnForward.isEnabled = tab.webView.canGoForward()

        updateTabCount()
        repository.saveActiveTabId(tab.id)
    }

    private fun closeTab(index: Int) {
        if (index < 0 || index >= tabs.size) return
        val tab = tabs[index]
        tab.webView.destroy()
        tabs.removeAt(index)

        if (tabs.isEmpty()) {
            createTab(prefs.homepage)
            switchToTab(0)
        } else {
            if (activeTabIndex >= tabs.size) activeTabIndex = tabs.size - 1
            switchToTab(activeTabIndex)
        }
        persistTabs()
    }

    private fun updateActiveTabInfo(url: String, title: String) {
        if (activeTabIndex < tabs.size) {
            tabs[activeTabIndex].url = url
            tabs[activeTabIndex].title = title
            updateTabCount()
        }
    }

    private fun persistTabs() {
        val tabItems = tabs.map { TabItem(it.id, it.title, it.url) }
        repository.saveTabs(tabItems)
        repository.saveActiveTabId(tabs[activeTabIndex].id)
    }

    private fun reloadActiveTab() {
        if (activeTabIndex < tabs.size) {
            val url = tabs[activeTabIndex].webView.url ?: tabs[activeTabIndex].url
            tabs[activeTabIndex].webView.loadUrl(url)
        }
    }

    private fun registerNetworkCallback() {
        val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Handler(Looper.getMainLooper()).post { netFreeClient?.onNetworkChanged() }
            }
            override fun onLost(network: Network) {
                Handler(Looper.getMainLooper()).post { netFreeClient?.onNetworkChanged() }
            }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                Handler(Looper.getMainLooper()).post { netFreeClient?.onNetworkChanged() }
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

    private fun handleDownload(url: String, contentDisposition: String?, mimeType: String?) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val fileName = guessFileName(url, contentDisposition, mimeType)
                val downloadDir = File(requireContext().getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), "NetKosher")
                if (!downloadDir.exists()) downloadDir.mkdirs()
                val safeFileName = fileName.ifBlank { "download_${System.currentTimeMillis()}" }
                val destFile = File(downloadDir, safeFileName)

                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val connection = java.net.URL(url).openConnection()
                    connection.connectTimeout = 30000
                    connection.readTimeout = 30000
                    connection.setRequestProperty("User-Agent", tabs[activeTabIndex].webView.settings.userAgentString)
                    connection.setRequestProperty("Referer", tabs[activeTabIndex].webView.url ?: "")
                    connection.getInputStream().use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    }
                }

                repository.addDownload(safeFileName, url, destFile.absolutePath, mimeType ?: "application/octet-stream")
                Handler(Looper.getMainLooper()).post {
                    if (_binding != null) {
                        android.widget.Toast.makeText(requireContext(), getString(R.string.download_complete, safeFileName), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    if (_binding != null) {
                        android.widget.Toast.makeText(requireContext(), getString(R.string.download_failed), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun guessFileName(url: String, contentDisposition: String?, mimeType: String?): String {
        var fileName = ""
        if (contentDisposition != null) {
            val regex = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            regex.find(contentDisposition)?.let { fileName = it.groupValues[1] }
        }
        if (fileName.isBlank()) {
            val decoded = URLDecoder.decode(url, "UTF-8")
            val path = decoded.substringAfterLast("/", "")
            val queryStripped = path.substringBefore("?")
            if (queryStripped.isNotBlank()) fileName = queryStripped
        }
        if (fileName.isBlank()) fileName = "download_${System.currentTimeMillis()}"
        return fileName
    }

    private fun setupToolbar() {
        binding.btnBack.setOnClickListener {
            if (tabs[activeTabIndex].webView.canGoBack()) tabs[activeTabIndex].webView.goBack()
        }
        binding.btnForward.setOnClickListener {
            if (tabs[activeTabIndex].webView.canGoForward()) tabs[activeTabIndex].webView.goForward()
        }
        binding.btnReload.setOnClickListener {
            tabs[activeTabIndex].webView.reload()
        }
        binding.btnHome.setOnClickListener {
            loadUrlSafely(prefs.homepage)
        }
        binding.btnMenu.setOnClickListener {
            showMainMenu()
        }
        binding.tabCountContainer.setOnClickListener {
            (activity as? MainActivity)?.showTabs()
        }
        binding.urlBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                navigateToUrl(binding.urlBar.text.toString())
                true
            } else false
        }
    }

    private fun navigateToUrl(input: String) {
        val url = input.trim()
        if (url.isEmpty()) return
        val finalUrl = when {
            url.startsWith("http://") || url.startsWith("https://") -> url
            url.contains(" ") -> "https://www.google.com/search?q=" + java.net.URLEncoder.encode(url, "UTF-8")
            url.contains(".") -> "https://$url"
            else -> "https://www.google.com/search?q=" + java.net.URLEncoder.encode(url, "UTF-8")
        }
        loadUrlSafely(finalUrl)
    }

    private fun loadUrlSafely(url: String) {
        tabs[activeTabIndex].url = url
        tabs[activeTabIndex].webView.loadUrl(url)
    }

    private fun showBlockedScreen() {
        val url = tabs.getOrNull(activeTabIndex)?.url ?: initialUrl ?: ""
        (activity as? MainActivity)?.showBlockedScreen(url)
    }

    private fun showMainMenu() {
        val popup = android.widget.PopupMenu(requireContext(), binding.btnMenu)
        popup.menuInflater.inflate(R.menu.browser_menu, popup.menu)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_new_tab -> { createTab(prefs.homepage); switchToTab(tabs.size - 1); persistTabs(); true }
                R.id.action_history -> { (activity as? MainActivity)?.showHistory(); true }
                R.id.action_downloads -> { (activity as? MainActivity)?.showDownloads(); true }
                R.id.action_private_mode -> {
                    prefs.privateMode = !prefs.privateMode
                    tabs[activeTabIndex].webView.reload()
                    updateModeIndicator()
                    true
                }
                R.id.action_desktop_mode -> {
                    prefs.desktopMode = !prefs.desktopMode
                    tabs[activeTabIndex].webView.settings.userAgentString =
                        if (prefs.desktopMode) {
                            tabs[activeTabIndex].webView.settings.userAgentString
                                .replace("Mobile", "eliboM").replace("Android", "diordnA")
                        } else {
                            android.webkit.WebSettings.getDefaultUserAgent(requireContext())
                        }
                    tabs[activeTabIndex].webView.reload()
                    updateModeIndicator()
                    true
                }
                R.id.action_language -> { (activity as? MainActivity)?.showLanguageSettings(); true }
                R.id.action_settings -> { (activity as? MainActivity)?.showSettings(); true }
                R.id.action_about -> { (activity as? MainActivity)?.showAbout(); true }
                else -> false
            }
        }
        popup.show()
    }

    private fun updateTabCount() {
        binding.tabCountText.text = tabs.size.toString()
    }

    private fun setupModeIndicator() {
        binding.btnExitMode.setOnClickListener {
            prefs.privateMode = false
            prefs.desktopMode = false
            tabs[activeTabIndex].webView.reload()
            updateModeIndicator()
        }
        updateModeIndicator()
    }

    private fun updateModeIndicator() {
        when {
            prefs.privateMode -> {
                binding.modeIndicatorBar.visibility = View.VISIBLE
                binding.modeIndicatorText.text = getString(R.string.private_mode_active)
                binding.modeIndicatorIcon.setImageResource(R.drawable.ic_shield)
                binding.modeIndicatorIcon.setColorFilter(resources.getColor(R.color.primary_dark, null))
            }
            prefs.desktopMode -> {
                binding.modeIndicatorBar.visibility = View.VISIBLE
                binding.modeIndicatorText.text = getString(R.string.desktop_mode_active)
                binding.modeIndicatorIcon.setImageResource(R.drawable.ic_home)
                binding.modeIndicatorIcon.setColorFilter(resources.getColor(R.color.primary_dark, null))
            }
            else -> {
                binding.modeIndicatorBar.visibility = View.GONE
            }
        }
    }

    private fun setupBackPressed() {
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (tabs[activeTabIndex].webView.canGoBack()) {
                        tabs[activeTabIndex].webView.goBack()
                    } else {
                        isEnabled = false
                        requireActivity().onBackPressed()
                    }
                }
            }
        )
    }

    override fun onResume() {
        super.onResume()
        for (tab in tabs) tab.webView.onResume()
        netFreeClient?.onNetworkChanged()
    }

    override fun onPause() {
        for (tab in tabs) tab.webView.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        unregisterNetworkCallback()
        netFreeClient?.destroy()
        for (tab in tabs) {
            tab.webView.apply {
                stopLoading()
                removeAllViews()
                destroy()
            }
        }
        tabs.clear()
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_URL = "url"
        fun newInstance(url: String?): BrowserFragment {
            return BrowserFragment().apply {
                arguments = Bundle().apply { putString(ARG_URL, url) }
            }
        }
    }
}
