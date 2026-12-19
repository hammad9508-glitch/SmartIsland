/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Privacy fork change: every network request in the app goes through this gate.
 */

package com.agupta07505.smartisland.util

import java.net.URL

/**
 * The only place that decides whether the app may contact a server.
 *
 * The fork has no INTERNET permission, and this gate allows no host at all, so every
 * request (weather, lyrics, GitHub update checks, IP-location lookups) is refused
 * before any connection is opened.
 */
object NetworkGate {
    private const val TAG = "NetworkGate"

    private val ALLOWED_HOSTS = emptySet<String>()

    /** True when [address] is an https address on an allowed host. */
    fun isAllowed(address: String): Boolean {
        val url = runCatching { URL(address) }.getOrNull() ?: return false
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        return url.host.lowercase() in ALLOWED_HOSTS
    }

    /**
     * Returns true when [address] may be fetched; logs and returns false otherwise.
     * Callers must return early (no connection) when this is false.
     */
    fun check(address: String): Boolean {
        val allowed = isAllowed(address)
        if (!allowed) {
            val host = runCatching { URL(address).host }.getOrDefault("invalid address")
            AppLogRecorder.w(TAG, "Blocked a network request to $host")
        }
        return allowed
    }
}
