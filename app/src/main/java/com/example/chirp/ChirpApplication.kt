package com.example.chirp

import android.app.Application
import android.content.Context
import android.provider.Settings
import com.example.chirp.data.ActiveSession
import com.example.chirp.data.AuthResult
import com.example.chirp.data.ChirpConfig
import com.example.chirp.data.ChirpHelpers
import com.example.chirp.data.ChirpState
import com.example.chirp.data.ChirpStorage
import com.example.chirp.data.DomainAppMapper
import com.example.chirp.data.EmergencyState
import com.example.chirp.data.FocusLogEntry
import com.example.chirp.data.LimitGroup
import com.example.chirp.data.SupabaseAuthClient
import com.example.chirp.data.SupabaseSyncManager
import com.example.chirp.data.UsageStatsTracker
import com.example.chirp.service.ChirpBlockerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

sealed class CardActionResult {
    data class Paired(val uid: String) : CardActionResult()
    data class SessionStarted(val minutes: Int) : CardActionResult()
    data class SessionEnded(val minutes: Int) : CardActionResult()
    data object SettingsUnlocked : CardActionResult()
    data object WrongCard : CardActionResult()
    data object NoActionNeeded : CardActionResult()
}

data class EmergencyResult(
    val ok: Boolean,
    val reason: String = "",
    val left: Int = 0
)

class ChirpApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var storage: ChirpStorage
        private set
    lateinit var authClient: SupabaseAuthClient
        private set
    lateinit var syncManager: SupabaseSyncManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        storage = ChirpStorage(this)
        authClient = SupabaseAuthClient(storage)
        syncManager = SupabaseSyncManager(storage, authClient)

        // Automatic continuous sync in the background whenever signed in
        appScope.launch {
            while (true) {
                if (storage.current.auth != null) {
                    refreshUsageStats()
                    syncManager.run(force = false)
                }
                delay(4000L)
            }
        }
    }

    fun isBlockerServiceEnabled(context: Context = this): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expected = "${context.packageName}/${ChirpBlockerService::class.java.name}"
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun startSession(minutes: Int) {
        val s = storage.current
        if (s.auth == null) return
        val now = System.currentTimeMillis()
        val endsAt = if (minutes > 0) now + minutes * 60_000L else null
        storage.update { it.copy(session = ActiveSession(now, endsAt)) }
        appScope.launch { syncManager.pushSession() }
    }

    fun endSession(viaCard: Boolean = false, viaTimer: Boolean = false): FocusLogEntry? {
        val currentSession = storage.current.session ?: return null
        val end = System.currentTimeMillis()
        val minutes = (((end - currentSession.startedAt) / 60_000.0).roundToInt()).coerceAtLeast(0)
        val entry = FocusLogEntry(
            start = currentSession.startedAt,
            end = end,
            minutes = minutes,
            source = "android"
        )
        storage.update { s ->
            s.copy(
                session = null,
                log = s.log + entry,
                cardUnlockCount = if (viaCard) s.cardUnlockCount + 1 else s.cardUnlockCount
            )
        }
        appScope.launch {
            syncManager.pushSession()
            syncManager.pushFinished(entry)
        }
        return entry
    }

    fun checkExpiredSession() {
        val s = storage.current
        val active = s.session ?: return
        val endsAt = active.endsAt ?: return
        if (System.currentTimeMillis() > endsAt + 1000L) {
            endSession(viaTimer = true)
        }
    }

    fun activateNuke(hours: Int = ChirpConfig.DEFAULT_NUKE_HOURS) {
        val target = System.currentTimeMillis() + hours * 3600_000L
        storage.update { s ->
            s.copy(
                nukeUntil = maxOf(s.nukeUntil, target),
                nukeCompletedCount = s.nukeCompletedCount + 1
            )
        }
        appScope.launch { syncManager.run(force = true) }
    }

    fun emergencyUnlock(): EmergencyResult {
        val s = storage.current
        if (s.auth == null) return EmergencyResult(false, "signed-out", 0)
        val thisMonday = ChirpHelpers.weekKey()
        val currentUsed = if (s.emergency.week == thisMonday) s.emergency.used else 0
        val left = maxOf(0, ChirpConfig.EMERGENCY_PER_WEEK - currentUsed)
        val hadSession = s.session != null
        val nuked = ChirpHelpers.isNuked(s)

        if (!hadSession && !nuked) {
            return EmergencyResult(false, "nothing", left)
        }
        if (left <= 0) {
            return EmergencyResult(false, "none-left", 0)
        }

        val nextUsed = currentUsed + 1
        val remainingLeft = maxOf(0, ChirpConfig.EMERGENCY_PER_WEEK - nextUsed)

        storage.update {
            it.copy(
                emergency = EmergencyState(week = thisMonday, used = nextUsed),
                nukeUntil = 0L,
                session = null
            )
        }
        if (hadSession) {
            val end = System.currentTimeMillis()
            val active = s.session
            if (active != null) {
                val minutes = (((end - active.startedAt) / 60_000.0).roundToInt()).coerceAtLeast(0)
                val entry = FocusLogEntry(start = active.startedAt, end = end, minutes = minutes, source = "android")
                storage.update { st -> st.copy(log = st.log + entry) }
                appScope.launch { syncManager.pushFinished(entry) }
            }
        }

        appScope.launch {
            try {
                val remoteUsed = syncManager.getRemoteEmergencyUsed(thisMonday)
                val finalUsed = maxOf(remoteUsed + 1, nextUsed)
                if (finalUsed > nextUsed) {
                    storage.update {
                        it.copy(emergency = EmergencyState(week = thisMonday, used = finalUsed))
                    }
                }
                syncManager.postEmergencyUnlock(thisMonday, finalUsed)
            } catch (_: Exception) {
                // If offline, count it locally and push later, always keeping the larger count
            }
        }

        return EmergencyResult(true, "", remainingLeft)
    }

    fun saveGroups(groups: List<LimitGroup>) {
        val s = storage.current
        if (ChirpHelpers.isLocked(s)) return
        storage.update { it.copy(groups = groups) }
        appScope.launch { syncManager.run(force = true) }
    }

    fun applySuggestedLimit(site: String, limitMin: Int, groupId: String) {
        val s = storage.current
        if (ChirpHelpers.isLocked(s)) return
        val cleanDomain = ChirpHelpers.normalizeDomain(site)
        val next = s.groups.toMutableList()
        val idx = next.indexOfFirst { it.id == groupId }.let { if (it >= 0) it else 0 }
        if (idx >= next.size) {
            next.add(
                LimitGroup(
                    id = "g${System.currentTimeMillis()}",
                    name = "Distractions",
                    limitMin = limitMin,
                    sites = if (cleanDomain.isNotEmpty()) listOf(cleanDomain) else emptyList()
                )
            )
        } else {
            val g = next[idx]
            val newSites = if (cleanDomain.isNotEmpty() && cleanDomain !in g.sites) {
                g.sites + cleanDomain
            } else g.sites
            next[idx] = g.copy(limitMin = limitMin, sites = newSites)
        }
        saveGroups(next)
    }

    fun toggleTheme() {
        storage.update { s ->
            s.copy(theme = if (s.theme == "dark") "light" else "dark")
        }
    }

    fun updateUserName(name: String) {
        storage.update { s ->
            s.copy(settings = s.settings.copy(userName = name.trim()))
        }
    }

    fun updateCardSettings(
        tapCardToStart: Boolean? = null,
        requireCardForSettings: Boolean? = null,
        label: String? = null
    ) {
        storage.update { s ->
            s.copy(
                settings = s.settings.copy(
                    tapCardToStart = tapCardToStart ?: s.settings.tapCardToStart,
                    requireCardForSettings = requireCardForSettings ?: s.settings.requireCardForSettings,
                    pairedCardLabel = label ?: s.settings.pairedCardLabel
                )
            )
        }
    }

    fun pairCard(uid: String) {
        storage.update { s ->
            s.copy(settings = s.settings.copy(pairedCardUid = uid.uppercase()))
        }
    }

    fun unpairCard() {
        storage.update { s ->
            s.copy(settings = s.settings.copy(pairedCardUid = ""))
        }
    }

    /**
     * Central handler for NFC/RFID card taps from either MainActivity or BlockedActivity.
     * - If pairing mode is active: binds the card hardware UID.
     * - If a focus session is active: requires matching paired card to unlock & ends on Chrome too!
     * - If idle & tapCardToStart is enabled: starts a focus session immediately!
     */
    fun handleCardTap(
        uid: String,
        pairingMode: Boolean,
        selectedStartMinutes: Int,
        unlockingSettings: Boolean = false
    ): CardActionResult {
        val cleanUid = uid.trim().uppercase()
        if (pairingMode) {
            pairCard(cleanUid)
            return CardActionResult.Paired(cleanUid)
        }
        val s = storage.current
        val paired = s.settings.pairedCardUid.trim().uppercase()
        // If no card paired yet, auto-pair on first tap while idle for effortless setup
        if (paired.isEmpty()) {
            if (s.session != null) {
                val entry = endSession(viaCard = true)
                return CardActionResult.SessionEnded(entry?.minutes ?: 0)
            }
            pairCard(cleanUid)
            return CardActionResult.Paired(cleanUid)
        }
        if (cleanUid != paired) {
            return CardActionResult.WrongCard
        }
        if (s.session != null) {
            val entry = endSession(viaCard = true)
            return CardActionResult.SessionEnded(entry?.minutes ?: 0)
        }
        if (unlockingSettings) {
            return CardActionResult.SettingsUnlocked
        }
        if (s.settings.tapCardToStart && s.auth != null) {
            startSession(selectedStartMinutes)
            return CardActionResult.SessionStarted(selectedStartMinutes)
        }
        return CardActionResult.NoActionNeeded
    }

    fun resetData() {
        if (ChirpHelpers.isNuked(storage.current)) return
        storage.update { it.copy(usage = emptyMap(), hourly = emptyMap(), log = emptyList()) }
    }

    suspend fun refreshUsageStats() = withContext(Dispatchers.IO) {
        if (!UsageStatsTracker.hasUsageAccess(this@ChirpApplication)) return@withContext
        val (freshUsage, freshHourly) = UsageStatsTracker.collectRecentUsage(this@ChirpApplication, days = 7)
        if (freshUsage.isEmpty()) return@withContext
        storage.update { s ->
            val mergedUsage = s.usage.toMutableMap()
            freshUsage.forEach { (day, hostMap) ->
                val existing = mergedUsage[day].orEmpty().toMutableMap()
                hostMap.forEach { (host, sec) ->
                    existing[host] = maxOf(existing[host] ?: 0.0, sec)
                }
                mergedUsage[day] = existing
            }
            val mergedHourly = s.hourly.toMutableMap()
            freshHourly.forEach { (day, hours) ->
                val existing = mergedHourly[day] ?: List(24) { 0.0 }
                mergedHourly[day] = List(24) { h ->
                    maxOf(existing.getOrElse(h) { 0.0 }, hours.getOrElse(h) { 0.0 })
                }
            }
            s.copy(usage = mergedUsage, hourly = mergedHourly)
        }
    }

    fun recordForegroundTick(packageName: String, seconds: Double) {
        if (seconds <= 0.0 || storage.current.auth == null) return
        if (DomainAppMapper.isNeverBlockPackage(this, packageName)) return
        val dayKey = ChirpHelpers.todayKey()
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val usageKey = DomainAppMapper.usageKeyForPackage(packageName)
        storage.update { s ->
            val dayMap = s.usage[dayKey].orEmpty().toMutableMap()
            dayMap[usageKey] = (dayMap[usageKey] ?: 0.0) + seconds
            val hours = s.hourly[dayKey]?.toMutableList() ?: MutableList(24) { 0.0 }
            hours[hour] = hours[hour] + seconds
            s.copy(
                usage = s.usage + (dayKey to dayMap),
                hourly = s.hourly + (dayKey to hours)
            )
        }
    }

    /**
     * Checks if [packageName] should currently be blocked and returns the matching group name
     * and whether it's blocked due to a focus session or daily limit.
     */
    fun getBlockReason(packageName: String): BlockInfo? {
        val s = storage.current
        if (s.auth == null) return null
        if (DomainAppMapper.isNeverBlockPackage(this, packageName)) return null

        // Check timer expiry first
        val session = s.session
        if (session?.endsAt != null && System.currentTimeMillis() > session.endsAt + 1000L) {
            endSession(viaTimer = true)
            return getBlockReason(packageName)
        }

        val dayUsage = s.usage[ChirpHelpers.todayKey()].orEmpty()
        for (g in s.groups) {
            if (!DomainAppMapper.isPackageInGroup(packageName, g)) continue
            val overLimit = g.limitMin != null && ChirpHelpers.groupUsageSec(g, dayUsage) >= g.limitMin * 60.0
            if (session != null) {
                return BlockInfo(
                    packageName = packageName,
                    appLabel = DomainAppMapper.appLabelForPackage(this, packageName),
                    groupName = g.name,
                    isFocusSession = true
                )
            }
            if (overLimit) {
                return BlockInfo(
                    packageName = packageName,
                    appLabel = DomainAppMapper.appLabelForPackage(this, packageName),
                    groupName = g.name,
                    isFocusSession = false
                )
            }
        }
        return null
    }

    suspend fun signIn(email: String, password: String): AuthResult {
        val res = authClient.signIn(email, password)
        if (res is AuthResult.Success) {
            appScope.launch {
                refreshUsageStats()
                syncManager.run(force = true)
            }
        }
        return res
    }

    suspend fun signUp(name: String, email: String, password: String): AuthResult {
        val res = authClient.signUp(name, email, password)
        if (res is AuthResult.Success) {
            appScope.launch {
                refreshUsageStats()
                syncManager.run(force = true)
            }
        }
        return res
    }

    companion object {
        @Volatile
        lateinit var instance: ChirpApplication
            private set
    }
}

data class BlockInfo(
    val packageName: String,
    val appLabel: String,
    val groupName: String,
    val isFocusSession: Boolean
)
