/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.service

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import androidx.core.graphics.drawable.toBitmap
import com.agupta07505.smartisland.data.INotificationRepository
import com.agupta07505.smartisland.model.IslandMode
import com.agupta07505.smartisland.model.IslandNotification

/**
 * Privacy fork: when an app comes to the front (from Recents, the home screen or another app), the island shows its
 * icon and name for about a second, like the iPhone. Only the package name of the app in front is used, nothing on
 * its screen is read. Apps without a launcher icon (permission dialogs, share sheets) and the home screen are skipped.
 */
internal class AppSwitchFlash(
    private val context: Context,
    private val repository: () -> INotificationRepository?,
    private val handler: Handler,
    private val canShow: () -> Boolean,
) {
    private val labels by lazy { AppLabelCache(context.packageManager) }
    private val launchable = HashMap<String, Boolean>()
    private val icons = object : LinkedHashMap<String, Bitmap?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap?>?) = size > ICON_CACHE_MAX
    }
    private var lastShown: String? = null
    private var pending: String? = null
    private var showing = false

    private val showRunnable = Runnable {
        val pkg = pending ?: return@Runnable
        pending = null
        if (!canShow()) return@Runnable
        val repo = repository() ?: return@Runnable
        // a call, music or a notification is already on the island: no extra bubble beside it
        if (repo.notifications.value.any { it.key != KEY }) return@Runnable
        lastShown = pkg
        showing = true
        val label = labels.labelOf(pkg)
        runCatching {
            repo.postNotification(
                IslandNotification(
                    key = KEY,
                    packageName = pkg,
                    appName = label,
                    title = label,
                    text = "",
                    category = CATEGORY,
                    mode = IslandMode.Notification,
                    timeMillis = System.currentTimeMillis(),
                    icon = iconOf(pkg),
                    smallIcon = iconOf(pkg),
                ),
                autoExpand = false
            )
        }
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, SHOW_MS)
    }

    private val hideRunnable = Runnable { hideNow() }

    /** An app's window came to the front. */
    fun onAppInFront(pkg: String) {
        if (pkg == context.packageName || pkg == lastShown || !isLaunchable(pkg)) return
        pending = pkg
        handler.removeCallbacks(showRunnable)
        // the first window of a switch can be a splash or a trampoline; wait for it to settle
        handler.postDelayed(showRunnable, SETTLE_MS)
    }

    /** The home screen or Recents came up: the next app that opens is a switch, even the same one again. */
    fun onLauncher() {
        lastShown = null
        cancelPending()
    }

    /** Screen off. The app that was in front stays "last shown", so unlocking back into it does not flash it. */
    fun reset() {
        cancelPending()
        hideNow()
    }

    fun stop() {
        handler.removeCallbacks(showRunnable)
        handler.removeCallbacks(hideRunnable)
    }

    private fun cancelPending() {
        pending = null
        handler.removeCallbacks(showRunnable)
    }

    private fun hideNow() {
        handler.removeCallbacks(hideRunnable)
        if (!showing) return
        showing = false
        runCatching { repository()?.removeNotification(KEY) }
    }

    private fun isLaunchable(pkg: String): Boolean = launchable.getOrPut(pkg) {
        runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
    }

    private fun iconOf(pkg: String): Bitmap? = icons.getOrPut(pkg) {
        runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX) }.getOrNull()
    }

    companion object {
        const val KEY = "system_app_switch"
        const val CATEGORY = "app_switch"
        private const val SETTLE_MS = 250L
        private const val SHOW_MS = 1300L
        private const val ICON_PX = 96
        private const val ICON_CACHE_MAX = 24
    }
}
