/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.ui

import android.app.KeyguardManager
import android.content.Context
import com.agupta07505.smartisland.model.IslandMode
import com.agupta07505.smartisland.model.IslandNotification

/** Privacy fork: the iPhone's tap rules for the collapsed island. */
internal object IphoneGestures {
    /**
     * A tap opens the card's app when it has one. System cards (battery, Wi-Fi, volume, the app flash), a ringing
     * call (its buttons are on the card) and anything on the lock screen open the card instead.
     */
    fun tapOpensApp(card: IslandNotification?, locked: Boolean): Boolean {
        if (card == null || locked) return false
        if (card.key.startsWith("system_") || card.contentIntent == null) return false
        if (card.mode == IslandMode.IncomingCall && (card.isCallRinging || card.isCallConnecting)) return false
        return true
    }

    fun locked(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true
}
