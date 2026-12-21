package com.example.chirp.data

data class ChirpUser(
    val id: String,
    val email: String,
    val name: String = ""
)

data class ChirpAuth(
    val mode: String, // "supabase" | "demo" | "guest"
    val user: ChirpUser,
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0L
)

data class LimitGroup(
    val id: String,
    val name: String,
    val limitMin: Int?, // null = no limit (only blocked during focus sessions)
    val sites: List<String>, // synced directly with Chrome extension
    val androidPackages: List<String> = emptyList() // extra Android-only apps picked by user
)

data class ActiveSession(
    val startedAt: Long,
    val endsAt: Long? // null = "Until I tap my card"
)

data class FocusLogEntry(
    val start: Long,
    val end: Long,
    val minutes: Int,
    val source: String = "android" // "android" | "chrome" | "ios"
)

data class EmergencyState(
    val week: String = "",
    val used: Int = 0
)

data class SyncStatus(
    val at: Long,
    val ok: Boolean,
    val error: String = ""
)

data class ChirpSettings(
    val userName: String = "",
    val pairedCardUid: String = "", // Hardware NFC/RFID UID (e.g. "04:A3:2F:91:BC:52:80")
    val pairedCardLabel: String = "Chirp Card",
    val tapCardToStart: Boolean = true,
    val requireCardForSettings: Boolean = false
)

data class ChirpState(
    val groups: List<LimitGroup> = defaultGroups(),
    val session: ActiveSession? = null,
    val log: List<FocusLogEntry> = emptyList(),
    val usage: Map<String, Map<String, Double>> = emptyMap(), // dayKey -> (hostOrPkg -> seconds)
    val hourly: Map<String, List<Double>> = emptyMap(), // dayKey -> 24 hourly buckets (seconds)
    val nukeUntil: Long = 0L,
    val auth: ChirpAuth? = null,
    val syncStatus: SyncStatus? = null,
    val syncPending: Boolean = false,
    val nukePending: Boolean = false,
    val groupsSig: String? = null,
    val emergency: EmergencyState = EmergencyState(),
    val theme: String = "light", // "light" | "dark"
    val settings: ChirpSettings = ChirpSettings(),
    val cardUnlockCount: Int = 0,
    val nukeCompletedCount: Int = 0
) {
    companion object {
        fun defaultGroups(): List<LimitGroup> = listOf(
            LimitGroup(
                id = "g1",
                name = "Distractions",
                limitMin = 60,
                sites = listOf("youtube.com", "instagram.com", "tiktok.com", "reddit.com", "x.com")
            )
        )
    }
}

data class WeeklySuggestion(
    val id: String,
    val site: String,
    val limitMin: Int,
    val suggestBlock: Boolean,
    val groupId: String,
    val groupName: String,
    val alreadyIn: Boolean,
    val score: Double,
    val title: String,
    val detail: String
)

data class BadgeItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val unlocked: Boolean,
    val progress: Float, // 0f..1f
    val progressLabel: String
)

data class RewardsSummary(
    val totalXp: Int,
    val level: Int,
    val levelTitle: String,
    val xpInLevel: Int,
    val xpForNextLevel: Int,
    val badges: List<BadgeItem>
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val mappedDomain: String?
)
