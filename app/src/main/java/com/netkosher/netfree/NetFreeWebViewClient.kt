package com.netkosher.netfree

import android.net.http.SslError
import android.util.Log
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.netkosher.data.PrefsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

class NetFreeWebViewClient(
    private val prefs: PrefsManager,
    private val onBlocked: () -> Unit,
    private val onAllowed: () -> Unit,
    private val onUrlLoading: (String) -> Unit,
    private val onPageFinished: (String, String) -> Unit
) : WebViewClient() {

    companion object {
        private const val TAG = "NetFreeWebViewClient"
        private const val CHECK_INTERVAL_MS = 15_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val checker = NetFreeConnectionChecker(prefs)

    @Volatile
    private var isNetFree: Boolean = false

    @Volatile
    private var hasInitialCheckCompleted: Boolean = false

    @Volatile
    private var isChecking: Boolean = false

    private var pendingCheckJob: Job? = null
    private var lastCheckTime: Long = 0L

    fun recheckConnection() {
        if (isChecking) return
        isChecking = true
        pendingCheckJob?.cancel()
        pendingCheckJob = scope.launch {
            val result = withContext(Dispatchers.IO) { checker.check() }
            lastCheckTime = System.currentTimeMillis()
            val wasNetFree = isNetFree
            when (result) {
                is NetFreeConnectionChecker.Result.Allowed -> {
                    isNetFree = true
                    hasInitialCheckCompleted = true
                    Log.i(TAG, "NetFree confirmed: ${result.matchDescription}")
                    if (!wasNetFree) {
                        onAllowed()
                    }
                }
                is NetFreeConnectionChecker.Result.Blocked -> {
                    isNetFree = false
                    hasInitialCheckCompleted = true
                    Log.i(TAG, "NetFree NOT detected — was previously: $wasNetFree")
                    onBlocked()
                }
                is NetFreeConnectionChecker.Result.Error -> {
                    if (!hasInitialCheckCompleted) {
                        isNetFree = false
                        hasInitialCheckCompleted = true
                        onBlocked()
                    }
                    Log.w(TAG, "Check error: ${result.message} — keeping current state")
                }
            }
            isChecking = false
        }
    }

    fun onNetworkChanged() {
        Log.i(TAG, "Network changed — rechecking")
        recheckConnection()
    }

    fun isConnectionAllowed(): Boolean = isNetFree && hasInitialCheckCompleted

    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
        if (request == null) return null

        if (!hasInitialCheckCompleted) {
            return createBlockedResponse()
        }

        if (!isNetFree) {
            if (request.isForMainFrame) {
                scope.launch { onBlocked() }
            }
            return createBlockedResponse()
        }

        val now = System.currentTimeMillis()
        if (lastCheckTime > 0 && (now - lastCheckTime) > CHECK_INTERVAL_MS) {
            recheckConnection()
        }

        return null
    }

    private fun createBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val url = request?.url?.toString() ?: return false
        onUrlLoading(url)
        return false
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (url != null) onUrlLoading(url)
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        val title = view?.title ?: url ?: ""
        if (url != null) {
            onPageFinished(url, title)
        }
    }

    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
        if (isNetFree) {
            Log.i(TAG, "SSL error while on NetFree — proceeding (CA interception expected)")
            handler?.proceed()
        } else {
            Log.w(TAG, "SSL error while NOT on NetFree — blocking")
            handler?.cancel()
        }
    }

    fun destroy() {
        pendingCheckJob?.cancel()
        scope.coroutineContext[Job]?.cancel()
    }
}
