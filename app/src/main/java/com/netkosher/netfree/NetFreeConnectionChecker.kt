package com.netkosher.netfree

import android.net.http.SslCertificate
import android.net.http.SslError
import android.util.Log
import com.netkosher.data.PrefsManager
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Checks whether the current network connection is a NetFree-filtered connection.
 *
 * Strategy:
 *  1. Connect to a known NetFree endpoint (e.g., https://netfree.me) and examine
 *     the TLS certificate chain presented by the server.
 *  2. If the certificate chain contains a NetFree CA, the device is on a
 *     NetFree-filtered network → allow browsing.
 *  3. If not, the device is NOT on NetFree → block all browsing.
 *
 * This approach only inspects certificate metadata (subject/issuer DN), not
 * traffic content. No TLS interception/decryption is performed by the app.
 */
class NetFreeConnectionChecker(private val prefs: PrefsManager) {

    companion object {
        private const val TAG = "NetFreeChecker"

        // Endpoints to probe for NetFree CA detection.
        private val PROBE_URLS = listOf(
            "https://google.com",
            "https://www.google.com",
            "https://netfree.me",
            "https://www.netfree.me"
        )

        // Timeout for the probe connection (ms)
        private const val PROBE_TIMEOUT_MS = 8000
    }

    /**
     * Result of a NetFree connection check.
     */
    sealed class Result {
        /** Device is on a NetFree-filtered network. Browsing is allowed. */
        data class Allowed(val matchDescription: String) : Result()
        /** Device is NOT on a NetFree network. Browsing must be blocked. */
        object Blocked : Result()
        /** Could not determine (network error, timeout, etc.). Default to blocked. */
        data class Error(val message: String) : Result()
    }

    /**
     * Synchronously check the connection. Call from a background thread.
     */
    fun check(): Result {
        var hadErrors = 0
        for (url in PROBE_URLS) {
            try {
                val result = probeUrl(url)
                if (result is Result.Allowed) return result
                if (result is Result.Error) hadErrors++
            } catch (e: Exception) {
                Log.w(TAG, "Probe to $url failed: ${e.message}")
                hadErrors++
            }
        }
        // If all probes failed due to errors, return Error (distinguish from 'not NetFree')
        return if (hadErrors == PROBE_URLS.size) {
            Result.Error("All probes failed")
        } else {
            // If probes ran but none matched NetFree, fail-closed: blocked
            Result.Blocked
        }
    }

    /**
     * Probe a single URL by connecting and inspecting the TLS certificate chain.
     */
    private fun probeUrl(url: String): Result {
        val javaUrl = java.net.URL(url)
        if (javaUrl.protocol != "https") return Result.Blocked

        // Use a custom TrustManager that captures the certificate chain
        // without actually validating it (we inspect, not validate).
        val chainHolder = mutableListOf<X509Certificate>()

        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                chainHolder.addAll(chain.toList())
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }

        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf<TrustManager>(trustManager), java.security.SecureRandom())
        val factory = sslContext.socketFactory

        val port = if (javaUrl.port > 0) javaUrl.port else 443
        val socket = factory.createSocket() as SSLSocket
        try {
            socket.soTimeout = PROBE_TIMEOUT_MS
            socket.connect(java.net.InetSocketAddress(javaUrl.host, port), PROBE_TIMEOUT_MS)
            socket.startHandshake()
        } finally {
            try { socket.close() } catch (_: Exception) { }
        }

        if (chainHolder.isEmpty()) {
            return Result.Error("No certificates received from $url")
        }

        val chain = chainHolder.toTypedArray()
        val match = NetFreeCertIdentifier.describeMatch(chain)
        return if (match != null) {
            Log.i(TAG, "NetFree detected: $match")
            Result.Allowed(match)
        } else {
            // Log the actual certificate subject for debugging
            val subj = chain.firstOrNull()?.subjectX500Principal?.name ?: "unknown"
            Log.i(TAG, "NetFree NOT detected. Leaf cert subject: $subj")
            Result.Blocked
        }
    }

    /**
     * Compute SHA-256 fingerprint of a certificate for logging.
     */
    fun certFingerprint(cert: X509Certificate): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    /**
     * Check the SSL error from a WebView's onReceivedSslError callback.
     * If the error is due to an untrusted (NetFree) CA, and we've opted in,
     * we can allow it. Otherwise, block.
     */
    fun shouldAllowSslError(error: SslError, prefs: PrefsManager): Boolean {
        if (!prefs.privacyPolicyAccepted) return false

        val cert = error.certificate
        val x509 = extractX509FromSslCertificate(cert)
        if (x509 != null) {
            return NetFreeCertIdentifier.isNetFreeCertificate(x509)
        }
        return false
    }

    /**
     * Extract X509Certificate from Android's SslCertificate.
     * Uses reflection since the bundle field is not public API.
     */
    private fun extractX509FromSslCertificate(sslCert: SslCertificate): X509Certificate? {
        return try {
            val bundleMethod = SslCertificate::class.java.getDeclaredMethod("getBundle")
            bundleMethod.isAccessible = true
            val bundle = bundleMethod.invoke(sslCert) as? android.os.Bundle ?: return null
            val rawCert = bundle.getByteArray("x509-certificate") ?: return null
            val cf = CertificateFactory.getInstance("X.509")
            cf.generateCertificate(rawCert.inputStream()) as X509Certificate
        } catch (t: Throwable) {
            Log.w(TAG, "Could not extract X509 from SslCertificate: ${t.message}")
            null
        }
    }
}
