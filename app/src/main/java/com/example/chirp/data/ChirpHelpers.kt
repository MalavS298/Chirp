package com.example.chirp.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Direct Kotlin port of chirp-extension/common.js + AI/ML recommendation & reward helpers.
 * Uses Calendar / SimpleDateFormat for full minSdk 24 compatibility.
 */
object ChirpHelpers {
    private fun dayFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun isoFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private val isoFallbackPatterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    fun toIso(ms: Long?): String? {
        if (ms == null || ms <= 0L) return null
        return isoFormatter().format(Date(ms))
    }

    fun parseIso(raw: String?): Long? {
        if (raw.isNullOrBlank() || raw == "null") return null
        val cleaned = raw.trim()
            .replace(Regex("\\+00:00$"), "Z")
            .replace(Regex("(\\.\\d{3})\\d+"), "$1")
        for (pattern in isoFallbackPatterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    if (pattern.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = fmt.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next format
            }
        }
        return null
    }

    fun todayKey(date: Date = Date()): String = dayFormatter().format(date)

    fun todayKey(ms: Long): String = todayKey(Date(ms))

    fun dayKeys(count: Int): List<String> {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -(count - 1))
        return List(count) {
            val k = todayKey(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            k
        }
    }

    fun siteMatch(host: String, domain: String): Boolean {
        val h = host.lowercase(Locale.US)
        val d = domain.lowercase(Locale.US)
        return h == d || h.endsWith(".$d")
    }

    fun inGroup(host: String, group: LimitGroup): Boolean {
        if (group.sites.any { siteMatch(host, it) }) return true
        if (group.androidPackages.any { it.equals(host, ignoreCase = true) }) return true
        val mapped = DomainAppMapper.domainForPackage(host)
        return mapped != null && group.sites.any { siteMatch(mapped, it) }
    }

    fun groupUsageSec(group: LimitGroup, dayUsage: Map<String, Double>): Double =
        dayUsage.entries.sumOf { (host, sec) -> if (inGroup(host, group)) sec else 0.0 }

    fun normalizeDomain(value: String): String =
        value.trim()
            .lowercase(Locale.US)
            .replace(Regex("^https?://"), "")
            .replace(Regex("^www\\."), "")
            .substringBefore("/")
            .substringBefore("?")

    fun fmtClock(secInput: Double): String {
        val sec = max(0L, secInput.toLong())
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        val mm = m.toString().padStart(2, '0')
        val ss = s.toString().padStart(2, '0')
        return if (h > 0) "$h:$mm:$ss" else "$mm:$ss"
    }

    fun fmtHM(minutes: Double): String {
        val minTotal = max(0, minutes.roundToInt())
        val h = minTotal / 60
        val m = minTotal % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun fmtHM(minutes: Int): String = fmtHM(minutes.toDouble())

    fun weekKey(date: Date = Date()): String {
        val cal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
        val diffFromMonday = (dayOfWeek + 5) % 7
        cal.add(Calendar.DAY_OF_YEAR, -diffFromMonday)
        return todayKey(cal.time)
    }

    fun emergencyLeft(state: ChirpState): Int {
        val e = state.emergency
        return if (e.week == weekKey()) max(0, ChirpConfig.EMERGENCY_PER_WEEK - e.used)
        else ChirpConfig.EMERGENCY_PER_WEEK
    }

    fun isNuked(state: ChirpState, nowMs: Long = System.currentTimeMillis()): Boolean =
        state.nukeUntil > nowMs

    fun isLocked(state: ChirpState, nowMs: Long = System.currentTimeMillis()): Boolean =
        state.session != null || isNuked(state, nowMs)

    fun isMonday(date: Date = Date()): Boolean {
        val cal = Calendar.getInstance().apply { time = date }
        return cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY
    }

    fun getCustomGreeting(userName: String, date: Date = Date()): String {
        val cal = Calendar.getInstance().apply { time = date }
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val salutation = when {
            h < 12 -> "Good morning"
            h < 18 -> "Good afternoon"
            else -> "Good evening"
        }
        val clean = userName.trim()
        return if (clean.isNotEmpty()) "$salutation, $clean" else salutation
    }

    fun dayStartMs(ms: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun focusMinForDay(state: ChirpState, key: String): Int =
        state.log.filter { todayKey(it.start) == key }.sumOf { it.minutes }

    fun dayTotals(state: ChirpState, key: String): Pair<Double, Double> {
        val u = state.usage[key] ?: emptyMap()
        var total = 0.0
        var dist = 0.0
        for ((host, sec) in u) {
            total += sec
            if (state.groups.any { inGroup(host, it) }) {
                dist += sec
            }
        }
        return total to dist
    }

    fun computeStreak(state: ChirpState): Int {
        val days = state.log.map { todayKey(it.start) }.toSet()
        if (days.isEmpty()) return 0
        var streak = 0
        val cal = Calendar.getInstance()
        if (!days.contains(todayKey(cal.time))) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        while (days.contains(todayKey(cal.time))) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    fun getWeeklyHoursSaved(state: ChirpState): Double {
        val keys7 = dayKeys(7).toSet()
        val focusMin7 = state.log
            .filter { todayKey(it.start) in keys7 }
            .sumOf { it.minutes.toDouble() }
        val blockedDistSec7 = keys7.sumOf { k ->
            val u = state.usage[k] ?: emptyMap()
            var savedSec = 0.0
            for (g in state.groups) {
                val used = groupUsageSec(g, u)
                if (g.limitMin != null && used >= g.limitMin * 60.0) {
                    savedSec += max(1800.0, g.limitMin * 30.0)
                }
            }
            savedSec
        }
        val realHours = (focusMin7 / 60.0) + (blockedDistSec7 / 3600.0)
        return (realHours * 10.0).roundToInt() / 10.0
    }

    fun computeMlDailyLimitMin(weeklyMinutes: Double, sessionsCount: Int): Int {
        val base = weeklyMinutes * 0.072 + min(sessionsCount, 30) * 0.1
        val rounded = (base / 5.0).roundToInt() * 5
        return max(15, min(90, rounded))
    }

    fun buildPersonalizedWeeklySuggestions(state: ChirpState): List<WeeklySuggestion> {
        val keys7 = dayKeys(7)
        val totals = mutableMapOf<String, Double>()
        val sessions = mutableMapOf<String, Int>()
        for (k in keys7) {
            val dayMap = state.usage[k] ?: continue
            for ((rawHost, sec) in dayMap) {
                if (sec <= 0.0) continue
                val h = normalizeDomain(rawHost).ifEmpty { rawHost }
                totals[h] = (totals[h] ?: 0.0) + sec
                sessions[h] = (sessions[h] ?: 0) + 1
            }
        }
        val firstGroup = state.groups.firstOrNull()
            ?: LimitGroup("g1", "Distractions", 60, emptyList())

        return totals.entries
            .map { (domain, sec) -> Triple(domain, sec / 60.0, sessions[domain] ?: 1) }
            .filter { it.second >= 45.0 }
            .map { (domain, weeklyMin, sessCount) ->
                val suggestedMin = computeMlDailyLimitMin(weeklyMin, sessCount)
                val shouldBlock = weeklyMin >= 600.0
                val alreadyIn = firstGroup.sites.any { siteMatch(domain, it) }
                val hoursStr = if (weeklyMin >= 60.0) {
                    val h = weeklyMin / 60.0
                    if (weeklyMin % 60.0 == 0.0) "${h.roundToInt()}h" else "${(h * 10).roundToInt() / 10.0}h"
                } else {
                    "${weeklyMin.roundToInt()}m"
                }
                val score = weeklyMin + sessCount * 3.0
                WeeklySuggestion(
                    id = "ml_sug_" + domain.replace(Regex("[^a-z0-9]"), "_"),
                    site = domain,
                    limitMin = suggestedMin,
                    suggestBlock = shouldBlock,
                    groupId = firstGroup.id,
                    groupName = firstGroup.name,
                    alreadyIn = alreadyIn,
                    score = score,
                    title = "Put a $suggestedMin min/day limit on $domain",
                    detail = if (shouldBlock) {
                        "AI/ML recap: You spent $hoursStr on $domain this week—try a ${suggestedMin}m/day cap or block."
                    } else {
                        "AI/ML recap: You spent $hoursStr on $domain this week—suggested ${suggestedMin}m/day in \"${firstGroup.name}\"."
                    }
                )
            }
            .sortedByDescending { it.score }
            .take(3)
    }

    /**
     * Exact same signature algorithm as sync.js so 3-way group merges between
     * Chrome and Android stay 100% consistent without clock skew bugs.
     */
    fun groupsSignature(groups: List<LimitGroup>): String {
        val sorted = groups.sortedBy { it.id }
        return buildString {
            append("[")
            sorted.forEachIndexed { idx, g ->
                if (idx > 0) append(",")
                append("[")
                append(quoteJson(g.id))
                append(",")
                append(quoteJson(g.name))
                append(",")
                append(g.limitMin?.toString() ?: "null")
                append(",[")
                g.sites.forEachIndexed { sIdx, s ->
                    if (sIdx > 0) append(",")
                    append(quoteJson(s))
                }
                append("]]")
            }
            append("]")
        }
    }

    private fun quoteJson(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    fun nameFromEmail(email: String): String {
        val prefix = email.substringBefore("@").replace(Regex("[._-]+"), " ").trim()
        return if (prefix.isEmpty()) "" else prefix.replaceFirstChar { it.uppercaseChar() }
    }

    fun formatAgo(atMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val s = max(0L, ((nowMs - atMs) / 1000L))
        return when {
            s < 60 -> "${s}s ago"
            s < 3600 -> "${s / 60}m ago"
            else -> "${s / 3600}h ago"
        }
    }

    fun maskUid(uid: String): String {
        if (uid.isBlank()) return "Not paired"
        val clean = uid.trim()
        return if (clean.length <= 8) clean else clean.take(5) + "•••" + clean.takeLast(5)
    }

    fun computeRewards(state: ChirpState): RewardsSummary {
        val totalFocusMin = state.log.sumOf { max(0, it.minutes) }
        val longestSession = state.log.maxOfOrNull { it.minutes } ?: 0
        val streak = computeStreak(state)
        val savedHours = getWeeklyHoursSaved(state)
        val sessionsCount = state.log.size
        val hasCard = state.settings.pairedCardUid.isNotBlank()
        val cardUnlocks = state.cardUnlockCount
        val nukes = state.nukeCompletedCount + if (isNuked(state)) 1 else 0

        val totalXp = totalFocusMin * 2 +
            streak * 35 +
            sessionsCount * 15 +
            cardUnlocks * 20 +
            (if (hasCard) 50 else 0) +
            nukes * 40

        val xpPerLevel = 250
        val level = (totalXp / xpPerLevel) + 1
        val xpInLevel = totalXp % xpPerLevel
        val levelTitle = when {
            level >= 15 -> "Chirp Legend"
            level >= 10 -> "Zen Hawk"
            level >= 7 -> "Deep Owl"
            level >= 4 -> "Focused Robin"
            level >= 2 -> "Early Bird"
            else -> "Hatchling"
        }

        val badges = listOf(
            BadgeItem(
                id = "first_chirp",
                title = "First Chirp",
                subtitle = "Finish your first focus session",
                unlocked = sessionsCount >= 1,
                progress = min(1f, sessionsCount / 1f),
                progressLabel = "${min(sessionsCount, 1)}/1 session"
            ),
            BadgeItem(
                id = "card_paired",
                title = "Card Keeper",
                subtitle = "Pair a physical RFID/NFC card",
                unlocked = hasCard,
                progress = if (hasCard) 1f else 0f,
                progressLabel = if (hasCard) "Paired" else "Not paired"
            ),
            BadgeItem(
                id = "deep_60",
                title = "Deep Focus",
                subtitle = "Complete a 60-minute session",
                unlocked = longestSession >= 60,
                progress = min(1f, longestSession / 60f),
                progressLabel = "${min(longestSession, 60)}/60m"
            ),
            BadgeItem(
                id = "streak_3",
                title = "3-Day Flock",
                subtitle = "Focus 3 days in a row",
                unlocked = streak >= 3,
                progress = min(1f, streak / 3f),
                progressLabel = "${min(streak, 3)}/3 days"
            ),
            BadgeItem(
                id = "streak_7",
                title = "Iron Wing",
                subtitle = "Hit a 7-day focus streak",
                unlocked = streak >= 7,
                progress = min(1f, streak / 7f),
                progressLabel = "${min(streak, 7)}/7 days"
            ),
            BadgeItem(
                id = "saved_5h",
                title = "Time Thief",
                subtitle = "Save 5+ hours in a week",
                unlocked = savedHours >= 5.0,
                progress = min(1f, (savedHours / 5.0).toFloat()),
                progressLabel = "${min(savedHours, 5.0)}/5h"
            ),
            BadgeItem(
                id = "nuke_lock",
                title = "Nuclear Resolve",
                subtitle = "Activate Nuke Mode lock",
                unlocked = nukes >= 1,
                progress = if (nukes >= 1) 1f else 0f,
                progressLabel = if (nukes >= 1) "Locked in!" else "0/1"
            ),
            BadgeItem(
                id = "card_5",
                title = "Tap Master",
                subtitle = "End 5 sessions with your card",
                unlocked = cardUnlocks >= 5,
                progress = min(1f, cardUnlocks / 5f),
                progressLabel = "${min(cardUnlocks, 5)}/5 taps"
            )
        )

        return RewardsSummary(
            totalXp = totalXp,
            level = level,
            levelTitle = levelTitle,
            xpInLevel = xpInLevel,
            xpForNextLevel = xpPerLevel,
            badges = badges
        )
    }

    fun passwordStrength(pw: String): Int {
        if (pw.isEmpty()) return 0
        var s = 0
        if (pw.length >= 8) s++
        if (pw.length >= 12) s++
        if (pw.any { it.isLowerCase() } && pw.any { it.isUpperCase() } && pw.any { it.isDigit() }) s++
        if (pw.any { !it.isLetterOrDigit() }) s++
        return if (pw.length < 8) min(s, 1) else max(s, 1)
    }
}
