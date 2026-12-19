/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util


/**
 * Reads the system's hotspot pages while they are on screen (the connected-device line) and flips the hotspot switch
 * when asked. For phones that post no hotspot notification and have no shell
 */
object HotspotSettingsAutomation {
    data class Item(val text: String, val isSwitch: Boolean, val checked: Boolean, val enabled: Boolean)

    private const val TURN_OFF_WINDOW_MS = 6_000L
    private val COUNT = Regex("""^\s*(\d+)\s+(?:connected\s+)?(?:device|client)s?(?:\s+connected)?\s*$""", RegexOption.IGNORE_CASE)
    private val NONE = Regex("""^\s*(?:no|zero)\s+(?:connected\s+)?(?:device|client)s?(?:\s+connected)?\s*$""", RegexOption.IGNORE_CASE)

    @Volatile var hotspotOn = false
    @Volatile var onCount: ((Int) -> Unit)? = null
    @Volatile var onToggled: (() -> Unit)? = null
    @Volatile private var turnOffUntilMs = 0L

    fun requestTurnOff(nowMs: Long) {
        turnOffUntilMs = nowMs + TURN_OFF_WINDOW_MS
    }

    internal fun countOf(texts: List<String>): Int? {
        for (text in texts) {
            COUNT.matchEntire(text)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
            if (NONE.matches(text)) return 0
        }
        return null
    }

    /** The first switch that is on and can be flipped, in reading order. */
    internal fun firstOnSwitch(items: List<Item>): Int? =
        items.indexOfFirst { it.isSwitch && it.checked && it.enabled }.takeIf { it >= 0 }

    // Privacy fork: the automation that read the Settings app's screen and tapped its hotspot
    // switch is removed; turning the hotspot off now just opens Settings for the user.
}
