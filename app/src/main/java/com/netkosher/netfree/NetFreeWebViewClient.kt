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
import kotlinx.coroutines.cancel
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
        val lang = prefs.language ?: "he"
        val message = if (lang.startsWith("he")) {
            """
            <html>
              <head><meta charset="utf-8"/></head>
              <body style="direction:rtl;font-family: sans-serif;">
                <h1>הגלישה נחסמה</h1>
                <p>על מנת לגלוש יש לחבר את המכשיר לרשת NetFree מסוננת.</p>
                <p><button onclick="location.reload()">נסה שוב</button></p>
              </body>
            </html>
            """.trimIndent()
        } else {
            """
            <html>
              <head><meta charset="utf-8"/></head>
              <body style="font-family: sans-serif;">
                <h1>Browsing blocked</h1>
                <p>Connect to a NetFree-filtered network to browse.</p>
                <p><button onclick="location.reload()">Try again</button></p>
              </body>
            </html>
            """.trimIndent()
        }
        return WebResourceResponse(
            "text/html",
            "UTF-8",
            ByteArrayInputStream(message.toByteArray(Charsets.UTF_8))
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
        if (error == null) {
            handler?.cancel()
            return
        }
        try {
            val allow = checker.shouldAllowSslError(error, prefs)
            if (allow) {
                Log.i(TAG, "SSL error allowed by NetFree policy, proceeding")
                handler?.proceed()
            } else {
                Log.w(TAG, "SSL error blocked")
                handler?.cancel()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error while handling SSL error: ${e.message}")
            handler?.cancel()
        }
    }

    fun destroy() {
        pendingCheckJob?.cancel()
        scope.cancel()
    }
}
