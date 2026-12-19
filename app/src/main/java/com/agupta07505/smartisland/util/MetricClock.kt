/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.agupta07505.smartisland.util

import android.app.Notification
import android.content.Context
import android.os.Build
import android.os.SystemClock
import java.time.Duration
import java.time.Instant

/**
 * Privacy fork: Android 17's MetricStyle, used by the stock Clock app's stopwatch and timer cards. It has no text
 * or chronometer for the island to read, but its TimeDifference metric holds the exact start (stopwatch) or end
 * (timer). Read by reflection, the app still builds against API 36.
 */
object MetricClock {
    private const val TEMPLATE = "android.app.Notification\$MetricStyle"
    private const val API_METRIC_STYLE = 37

    /** startWallMs for a running stopwatch, endWallMs for a running timer, pausedMs for a paused one. */
    data class Reading(val stopwatch: Boolean, val zeroWallMs: Long?, val pausedMs: Long?)

    fun isMetricStyle(notification: Notification): Boolean =
        Build.VERSION.SDK_INT >= API_METRIC_STYLE &&
            runCatching { notification.extras?.getString(Notification.EXTRA_TEMPLATE) == TEMPLATE }
                .getOrDefault(false)

    fun read(context: Context?, notification: Notification, wantStopwatch: Boolean): Reading? {
        if (context == null || !isMetricStyle(notification)) return null
        return runCatching { readTimeDifference(context, notification, wantStopwatch) }
            .onFailure { AppLogRecorder.w("ClockTrace", "metric clock unreadable: ${it.javaClass.simpleName}") }
            .getOrNull()
    }

    private fun readTimeDifference(context: Context, notification: Notification, wantStopwatch: Boolean): Reading? {
        val style = Notification.Builder.recoverBuilder(context, notification).style ?: return null
        val styleClass = style.javaClass
        val critical = runCatching { styleClass.getMethod("getCriticalMetric").invoke(style) }.getOrNull()
        val all = (styleClass.getMethod("getMetrics").invoke(style) as? List<*>).orEmpty()
        for (metric in (listOfNotNull(critical) + all.filterNotNull())) {
            val value = metricValue(metric) ?: continue
            val vc = value.javaClass
            if (vc.simpleName != "TimeDifference") continue
            val stopwatch = vc.getMethod("isStopwatch").invoke(value) == true
            val timer = vc.getMethod("isTimer").invoke(value) == true
            if (wantStopwatch && !stopwatch) continue
            if (!wantStopwatch && !timer) continue
            val paused = vc.getMethod("getPausedDuration").invoke(value) as? Duration
            if (paused != null) {
                AppLogRecorder.i("ClockTrace", "metric ${kind(stopwatch)} paused at ${paused.seconds}s")
                return Reading(stopwatch, null, paused.toMillis().coerceAtLeast(0L))
            }
            val nowWall = System.currentTimeMillis()
            val zeroElapsed = vc.getMethod("getZeroElapsedRealtime").invoke(value) as? Long
            val zeroWall = zeroElapsed?.let { nowWall - (SystemClock.elapsedRealtime() - it) }
                ?: (vc.getMethod("getZeroTime").invoke(value) as? Instant)?.toEpochMilli()
                ?: continue
            AppLogRecorder.i("ClockTrace", "metric ${kind(stopwatch)} running, ${(nowWall - zeroWall) / 1000L}s from zero")
            return Reading(stopwatch, zeroWall, null)
        }
        return null
    }

    private fun kind(stopwatch: Boolean) = if (stopwatch) "stopwatch" else "timer"

    /** Metric's value getter, found by its return type so the exact method name does not matter. */
    private fun metricValue(metric: Any): Any? = metric.javaClass.methods.firstOrNull {
        it.parameterCount == 0 && it.returnType.name.startsWith("android.app.Notification\$Metric\$")
    }?.invoke(metric)
}
