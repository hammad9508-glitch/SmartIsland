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
 * Only Open-Meteo's weather, geocoding and air-quality services are allowed, over https.
 * Every other host (lyrics, GitHub update checks, IP-location lookups, custom weather
 * providers) is refused before any connection is opened.
 */
object NetworkGate {
    private const val TAG = "NetworkGate"

    private val ALLOWED_HOSTS = setOf(
        "api.open-meteo.com",
        "geocoding-api.open-meteo.com",
        "air-quality-api.open-meteo.com"
    )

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
