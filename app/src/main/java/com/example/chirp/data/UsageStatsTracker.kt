package com.example.chirp.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

/**
 * Pulls accurate per-app daily usage and 24-hour activity buckets from Android UsageStatsManager.
 * Maps known apps to their Chrome domains (e.g. youtube.com, instagram.com) so insights stay unified.
 */
object UsageStatsTracker {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Returns (usageMap, hourlyMap) for the past [days] days (including today),
     * filtered to user launchable apps (excluding Chirp itself & core system UI).
     */
    fun collectRecentUsage(
        context: Context,
        days: Int = 7
    ): Pair<Map<String, Map<String, Double>>, Map<String, List<Double>>> {
        if (!hasUsageAccess(context)) return emptyMap<String, Map<String, Double>>() to emptyMap()

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }
        val startMs = cal.timeInMillis
        val endMs = System.currentTimeMillis()

        val usageByDay = mutableMapOf<String, MutableMap<String, Double>>()
        val hourlyByDay = mutableMapOf<String, MutableList<Double>>()
        val activeStart = mutableMapOf<String, Long>()

        val events = try {
            usm.queryEvents(startMs, endMs)
        } catch (_: Exception) {
            return emptyMap<String, Map<String, Double>>() to emptyMap()
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (DomainAppMapper.isNeverBlockPackage(context, pkg)) continue

            @Suppress("DEPRECATION")
            val isResumed = event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED)
            @Suppress("DEPRECATION")
            val isPaused = event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    event.eventType == UsageEvents.Event.ACTIVITY_PAUSED)

            if (isResumed) {
                activeStart[pkg] = event.timeStamp
            } else if (isPaused) {
                val started = activeStart.remove(pkg) ?: continue
                val durMs = event.timeStamp - started
                if (durMs in 1000L..(6 * 3600_000L)) {
                    recordInterval(pkg, started, event.timeStamp, usageByDay, hourlyByDay)
                }
            }
        }

        // Credit any currently open app up to "now" (capped at 1 hour for safety)
        activeStart.forEach { (pkg, started) ->
            val durMs = (endMs - started).coerceAtMost(3600_000L)
            if (durMs >= 1000L) {
                recordInterval(pkg, started, started + durMs, usageByDay, hourlyByDay)
            }
        }

        return usageByDay to hourlyByDay
    }

    private fun recordInterval(
        pkg: String,
        startMs: Long,
        endMs: Long,
        usageByDay: MutableMap<String, MutableMap<String, Double>>,
        hourlyByDay: MutableMap<String, MutableList<Double>>
    ) {
        val key = DomainAppMapper.usageKeyForPackage(pkg)
        val cal = Calendar.getInstance().apply { timeInMillis = startMs }
        var cursor = startMs
        while (cursor < endMs) {
            cal.timeInMillis = cursor
            val dayKey = ChirpHelpers.todayKey(cal.time)
            val hour = cal.get(Calendar.HOUR_OF_DAY)

            cal.set(Calendar.MINUTE, 59)
            cal.set(Calendar.SECOND, 59)
            cal.set(Calendar.MILLISECOND, 999)
            val endOfHour = (cal.timeInMillis + 1L).coerceAtMost(endMs)
            val secs = (endOfHour - cursor) / 1000.0

            val dayMap = usageByDay.getOrPut(dayKey) { mutableMapOf() }
            dayMap[key] = (dayMap[key] ?: 0.0) + secs

            val hoursList = hourlyByDay.getOrPut(dayKey) { MutableList(24) { 0.0 } }
            hoursList[hour] = hoursList[hour] + secs

            cursor = endOfHour
        }
    }
}
