package com.netkosher.netfree

import java.security.cert.X509Certificate
import javax.net.ssl.SSLSession

/**
 * NetFree certificate identification.
 *
 * NetFree (נטפרי) is a filtered internet provider that uses a custom CA
 * for TLS interception on its network. When the device is connected through
 * a NetFree-filtered connection, HTTPS responses present certificates signed
 * by the NetFree CA.
 *
 * We identify this by checking the certificate chain for known NetFree CA
 * subject patterns. We do NOT decrypt or inspect traffic content — we only
 * examine the certificate metadata (subject/issuer DN) that is already
 * available during the TLS handshake.
 */
object NetFreeCertIdentifier {

    /**
     * Known NetFree CA subject patterns (case-insensitive substring match).
     * These are the CA certificates NetFree uses for TLS filtering.
     */
    private val NETFREE_CA_PATTERNS = listOf(
        "netfree",
        "net free",
        "netfree-me",
        "נטפרי",
        "telzar",
        "019 telzar",
        "kavnet",
        "rimon"
    ).map { it.lowercase() }

    /**
     * Known NetFree server certificate subject patterns.
     * When NetFree intercepts, the leaf certificate often contains these markers.
     */
    private val NETFREE_SERVER_PATTERNS = listOf(
        "netfree",
        "נטפרי"
    ).map { it.lowercase() }

    /**
     * Check whether the certificate chain indicates a NetFree-filtered connection.
     *
     * @param chain the certificate chain from the TLS handshake
     * @return true if a NetFree CA or server certificate is found in the chain
     */
    fun isNetFreeConnection(chain: Array<X509Certificate>): Boolean {
        for (cert in chain) {
            val subject = cert.subjectX500Principal?.name?.lowercase() ?: ""
            val issuer = cert.issuerX500Principal?.name?.lowercase() ?: ""

            // Check if any CA in the chain matches NetFree patterns
            for (pattern in NETFREE_CA_PATTERNS) {
                if (subject.contains(pattern) || issuer.contains(pattern)) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Check a single certificate (e.g., the leaf cert) for NetFree markers.
     */
    fun isNetFreeCertificate(cert: X509Certificate): Boolean {
        val subject = cert.subjectX500Principal?.name?.lowercase() ?: ""
        val issuer = cert.issuerX500Principal?.name?.lowercase() ?: ""
        return NETFREE_CA_PATTERNS.any { subject.contains(it) || issuer.contains(it) }
    }

    /**
     * Extract a human-readable description of why a certificate was identified
     * as NetFree, for logging/debugging purposes.
     */
    fun describeMatch(chain: Array<X509Certificate>): String? {
        for ((index, cert) in chain.withIndex()) {
            val subject = cert.subjectX500Principal?.name ?: ""
            val issuer = cert.issuerX500Principal?.name ?: ""
            val subjectLower = subject.lowercase()
            val issuerLower = issuer.lowercase()
            for (pattern in NETFREE_CA_PATTERNS) {
                if (subjectLower.contains(pattern) || issuerLower.contains(pattern)) {
                    return "Chain[$index] subject='$subject' issuer='$issuer' matched '$pattern'"
                }
            }
        }
        return null
    }
}
