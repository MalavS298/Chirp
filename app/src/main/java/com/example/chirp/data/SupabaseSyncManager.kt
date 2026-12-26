package com.example.chirp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Direct Kotlin port of chirp-extension/sync.js talking to Supabase PostgREST.
 *  - active_session : live focus session across Chrome & Android (RFID card tap ends both!)
 *  - focus_sessions : finished sessions for streaks/insights/rewards
 *  - usage_daily    : per-day Android app usage + hourly buckets (device="android")
 *  - groups         : limit groups synced via 3-way signature compare
 *  - user_state     : Nuke Mode lock (longest lock wins across devices)
 */
class SupabaseSyncManager(
    private val storage: ChirpStorage,
    private val authClient: SupabaseAuthClient
) {
    private val mutex = Mutex()
    private var lastPull = 0L
    private var lastBulk = 0L

    private val restBase: String
        get() = ChirpConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1"

    private fun setStatus(ok: Boolean, error: String = "") {
        storage.update { it.copy(syncStatus = SyncStatus(System.currentTimeMillis(), ok, error)) }
    }

    private suspend fun api(
        path: String,
        method: String = "GET",
        body: String? = null,
        prefer: String? = null
    ): String? = withContext(Dispatchers.IO) {
        authClient.refreshIfNeeded()
        var a = storage.current.auth
        if (a == null || a.mode != "supabase") return@withContext null

        fun execute(token: String): Pair<Int, String> {
            val conn = (URL(restBase + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("apikey", ChirpConfig.SUPABASE_ANON_KEY)
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                if (prefer != null) setRequestProperty("Prefer", prefer)
                doOutput = body != null
            }
            return try {
                if (body != null) {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val txt = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } } ?: ""
                code to txt
            } finally {
                conn.disconnect()
            }
        }

        var (code, txt) = execute(a.accessToken)
        if (code == 401) {
            authClient.refreshIfNeeded(force = true)
            a = storage.current.auth ?: throw IllegalStateException("Signed out")
            val retry = execute(a.accessToken)
            code = retry.first
            txt = retry.second
        }
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code ${txt.take(140)}")
        }
        txt.ifBlank { "[]" }
    }

    suspend fun pushSession() {
        val s = storage.current
        val a = s.auth ?: return
        if (a.mode != "supabase") return
        try {
            val payload = JSONObject().apply {
                put("user_id", a.user.id)
                put("active", s.session != null)
                put("started_at", ChirpHelpers.toIso(s.session?.startedAt) ?: JSONObject.NULL)
                put("ends_at", ChirpHelpers.toIso(s.session?.endsAt) ?: JSONObject.NULL)
                put("updated_by", "android")
            }
            api(
                path = "/active_session?on_conflict=user_id",
                method = "POST",
                body = payload.toString(),
                prefer = "resolution=merge-duplicates,return=minimal"
            )
            if (storage.current.syncPending) {
                storage.update { it.copy(syncPending = false) }
            }
        } catch (e: Exception) {
            storage.update { it.copy(syncPending = true) }
            setStatus(false, e.message ?: "Sync failed")
        }
    }

    private fun endSessionLocallyFromRemote() {
        val now = System.currentTimeMillis()
        storage.update { s ->
            val active = s.session ?: return@update s
            val mins = (((now - active.startedAt) / 60000.0).roundToInt()).coerceAtLeast(0)
            val entry = FocusLogEntry(
                start = active.startedAt,
                end = now,
                minutes = mins,
                source = "android"
            )
            s.copy(session = null, log = s.log + entry)
        }
    }

    private suspend fun pullSession(s: ChirpState) {
        if (s.syncPending) {
            pushSession()
            return
        }
        val raw = api("/active_session?select=active,started_at,ends_at,updated_by&limit=1") ?: return
        val arr = JSONArray(raw)
        if (arr.length() == 0) return
        val r = arr.getJSONObject(0)
        val active = r.optBoolean("active", false)
        val startedAt = ChirpHelpers.parseIso(r.optString("started_at")) ?: System.currentTimeMillis()
        val endsAt = ChirpHelpers.parseIso(r.optString("ends_at"))
        val live = active && (endsAt == null || endsAt > System.currentTimeMillis())

        val currentSession = storage.current.session
        if (live && currentSession == null) {
            storage.update { it.copy(session = ActiveSession(startedAt, endsAt)) }
        } else if (!live && currentSession != null) {
            endSessionLocallyFromRemote()
        }
    }

    suspend fun pushFinished(entry: FocusLogEntry) {
        val a = storage.current.auth ?: return
        if (a.mode != "supabase") return
        try {
            val payload = JSONObject().apply {
                put("user_id", a.user.id)
                put("started_at", ChirpHelpers.toIso(entry.start))
                put("ended_at", ChirpHelpers.toIso(entry.end))
                put("minutes", entry.minutes)
                put("source", entry.source)
            }
            api(
                path = "/focus_sessions?on_conflict=user_id,started_at,source",
                method = "POST",
                body = payload.toString(),
                prefer = "resolution=ignore-duplicates,return=minimal"
            )
        } catch (_: Exception) {
            // pushBulk retries recent sessions later
        }
    }

    private suspend fun syncGroups(s: ChirpState, a: ChirpAuth) {
        val raw = api("/groups?select=id,name,limit_min,sites&order=id") ?: return
        val arr = JSONArray(raw)
        val existingPkgsById = s.groups.associate { it.id to it.androidPackages }
        val remote = buildList {
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                val id = r.optString("id")
                val sites = buildList {
                    val sa = r.optJSONArray("sites") ?: JSONArray()
                    for (j in 0 until sa.length()) add(sa.optString(j))
                }
                add(
                    LimitGroup(
                        id = id,
                        name = r.optString("name"),
                        limitMin = if (r.isNull("limit_min")) null else r.optInt("limit_min"),
                        sites = sites,
                        androidPackages = existingPkgsById[id].orEmpty()
                    )
                )
            }
        }

        val rs = ChirpHelpers.groupsSignature(remote)
        val ls = ChirpHelpers.groupsSignature(s.groups)
        val last = s.groupsSig
        val adopt = if (last == null) remote.isNotEmpty() else (rs != last && ls == last)

        if (adopt) {
            storage.update { it.copy(groups = remote, groupsSig = rs) }
            return
        }
        if (last == null || ls != last) {
            if (s.groups.isNotEmpty()) {
                val payload = JSONArray().apply {
                    s.groups.forEach { g ->
                        put(JSONObject().apply {
                            put("user_id", a.user.id)
                            put("id", g.id)
                            put("name", g.name)
                            if (g.limitMin == null) put("limit_min", JSONObject.NULL) else put("limit_min", g.limitMin)
                            put("sites", JSONArray(g.sites))
                        })
                    }
                }
                api(
                    path = "/groups?on_conflict=user_id,id",
                    method = "POST",
                    body = payload.toString(),
                    prefer = "resolution=merge-duplicates,return=minimal"
                )
                val keep = s.groups.joinToString(",") { g ->
                    "\"${g.id.replace(Regex("[^\\w-]"), "")}\""
                }
                val encodedKeep = URLEncoder.encode(keep, "UTF-8")
                api(
                    path = "/groups?user_id=eq.${a.user.id}&id=not.in.($encodedKeep)",
                    method = "DELETE",
                    prefer = "return=minimal"
                )
            } else {
                api(
                    path = "/groups?user_id=eq.${a.user.id}",
                    method = "DELETE",
                    prefer = "return=minimal"
                )
            }
            storage.update { it.copy(groupsSig = ls) }
        }
    }

    suspend fun getRemoteEmergencyUsed(thisMonday: String): Int {
        val raw = api("/user_state?select=emergency_week,emergency_used&limit=1") ?: return 0
        val arr = JSONArray(raw)
        if (arr.length() == 0) return 0
        val r = arr.getJSONObject(0)
        return if (r.optString("emergency_week", "") == thisMonday) r.optInt("emergency_used", 0) else 0
    }

    suspend fun postEmergencyUnlock(thisMonday: String, used: Int) {
        val a = storage.current.auth ?: return
        if (a.mode != "supabase") return
        val userStatePayload = JSONObject().apply {
            put("user_id", a.user.id)
            put("nuke_until", JSONObject.NULL)
            put("emergency_week", thisMonday)
            put("emergency_used", used)
        }
        api(
            path = "/user_state?on_conflict=user_id",
            method = "POST",
            body = userStatePayload.toString(),
            prefer = "resolution=merge-duplicates,return=minimal"
        )

        val sessionPayload = JSONObject().apply {
            put("user_id", a.user.id)
            put("active", false)
            put("started_at", JSONObject.NULL)
            put("ends_at", JSONObject.NULL)
            put("updated_by", "android")
        }
        api(
            path = "/active_session?on_conflict=user_id",
            method = "POST",
            body = sessionPayload.toString(),
            prefer = "resolution=merge-duplicates,return=minimal"
        )
    }

    suspend fun clearNuke() {
        val a = storage.current.auth ?: return
        if (a.mode != "supabase") return
        try {
            val thisMonday = ChirpHelpers.weekKey()
            val s = storage.current
            val curLocalUsed = if (s.emergency.week == thisMonday) s.emergency.used else 0
            val payload = JSONObject().apply {
                put("user_id", a.user.id)
                put("nuke_until", JSONObject.NULL)
                put("emergency_week", thisMonday)
                put("emergency_used", curLocalUsed)
            }
            api(
                path = "/user_state?on_conflict=user_id",
                method = "POST",
                body = payload.toString(),
                prefer = "resolution=merge-duplicates,return=minimal"
            )
            storage.update { it.copy(nukePending = false) }
        } catch (e: Exception) {
            storage.update { it.copy(nukePending = true) }
            setStatus(false, e.message ?: "Failed to clear Nuke lock")
        }
    }

    private suspend fun syncUserState(s: ChirpState, a: ChirpAuth) {
        if (s.nukePending) {
            clearNuke()
            return
        }
        val thisMonday = ChirpHelpers.weekKey()
        val raw = api("/user_state?select=nuke_until,emergency_week,emergency_used&limit=1") ?: return
        val arr = JSONArray(raw)
        val remoteMs = if (arr.length() > 0) {
            ChirpHelpers.parseIso(arr.getJSONObject(0).optString("nuke_until")) ?: 0L
        } else 0L

        val remoteWeek = if (arr.length() > 0) arr.getJSONObject(0).optString("emergency_week", "") else ""
        val remoteUsed = if (arr.length() > 0) arr.getJSONObject(0).optInt("emergency_used", 0) else 0

        val remoteUsedForMonday = if (remoteWeek == thisMonday) remoteUsed else 0
        val localUsedForMonday = if (s.emergency.week == thisMonday) s.emergency.used else 0

        // Always keeping the larger count for this Monday
        val bestUsed = max(remoteUsedForMonday, localUsedForMonday)
        val bestWeek = if (bestUsed > 0) thisMonday else (s.emergency.week.ifBlank { remoteWeek.ifBlank { thisMonday } })
        val bestNukeMs = max(remoteMs, s.nukeUntil)

        if (bestUsed > localUsedForMonday || bestNukeMs > s.nukeUntil || (s.emergency.week != bestWeek && bestWeek.isNotEmpty())) {
            storage.update { current ->
                current.copy(
                    nukeUntil = bestNukeMs,
                    emergency = EmergencyState(week = bestWeek, used = bestUsed)
                )
            }
        }

        val current = storage.current
        val curLocalUsed = if (current.emergency.week == thisMonday) current.emergency.used else 0
        if (current.nukePending || current.nukeUntil > remoteMs || curLocalUsed > remoteUsedForMonday) {
            val payload = JSONObject().apply {
                put("user_id", a.user.id)
                put("nuke_until", ChirpHelpers.toIso(current.nukeUntil.takeIf { it > System.currentTimeMillis() }) ?: JSONObject.NULL)
                put("emergency_week", thisMonday)
                put("emergency_used", curLocalUsed)
            }
            api(
                path = "/user_state?on_conflict=user_id",
                method = "POST",
                body = payload.toString(),
                prefer = "resolution=merge-duplicates,return=minimal"
            )
            storage.update { it.copy(nukePending = false) }
        }
    }

    private suspend fun pushBulkAndPullSessions(s: ChirpState, a: ChirpAuth) {
        val daysArr = JSONArray()
        ChirpHelpers.dayKeys(2).forEach { dayKey ->
            val hosts = s.usage[dayKey] ?: return@forEach
            val hoursList = s.hourly[dayKey] ?: List(24) { 0.0 }
            daysArr.put(JSONObject().apply {
                put("user_id", a.user.id)
                put("day", dayKey)
                put("device", "android")
                put("hosts", JSONObject().apply {
                    hosts.forEach { (k, v) -> put(k, v.roundToInt()) }
                })
                put("hours", JSONArray().apply {
                    hoursList.forEach { put(it.roundToInt()) }
                })
            })
        }
        if (daysArr.length() > 0) {
            api(
                path = "/usage_daily?on_conflict=user_id,day,device",
                method = "POST",
                body = daysArr.toString(),
                prefer = "resolution=merge-duplicates,return=minimal"
            )
        }

        val androidLog = s.log.filter { it.source == "android" }.takeLast(100)
        if (androidLog.isNotEmpty()) {
            val logArr = JSONArray().apply {
                androidLog.forEach { e ->
                    put(JSONObject().apply {
                        put("user_id", a.user.id)
                        put("started_at", ChirpHelpers.toIso(e.start))
                        put("ended_at", ChirpHelpers.toIso(e.end))
                        put("minutes", e.minutes)
                        put("source", "android")
                    })
                }
            }
            api(
                path = "/focus_sessions?on_conflict=user_id,started_at,source",
                method = "POST",
                body = logArr.toString(),
                prefer = "resolution=ignore-duplicates,return=minimal"
            )
        }

        // Pull recent remote sessions (e.g. Chrome sessions) so streaks & rewards unify both devices
        val remoteRaw = api("/focus_sessions?select=started_at,ended_at,minutes,source&order=started_at.desc&limit=100")
        if (remoteRaw != null) {
            val remoteArr = JSONArray(remoteRaw)
            val remoteEntries = buildList {
                for (i in 0 until remoteArr.length()) {
                    val r = remoteArr.getJSONObject(i)
                    val start = ChirpHelpers.parseIso(r.optString("started_at")) ?: continue
                    val end = ChirpHelpers.parseIso(r.optString("ended_at")) ?: start
                    add(
                        FocusLogEntry(
                            start = start,
                            end = end,
                            minutes = r.optInt("minutes", 0),
                            source = r.optString("source", "chrome")
                        )
                    )
                }
            }
            if (remoteEntries.isNotEmpty()) {
                storage.update { current ->
                    val byKey = LinkedHashMap<String, FocusLogEntry>()
                    current.log.forEach { byKey["${it.start / 1000}_${it.source}"] = it }
                    remoteEntries.forEach { e ->
                        val k = "${e.start / 1000}_${e.source}"
                        if (!byKey.containsKey(k)) byKey[k] = e
                    }
                    val merged = byKey.values.sortedBy { it.start }.takeLast(500)
                    current.copy(log = merged)
                }
            }
        }
    }

    suspend fun run(force: Boolean = false) {
        if (!mutex.tryLock()) return
        try {
            val s = storage.current
            val a = s.auth ?: return
            if (a.mode != "supabase") return
            val now = System.currentTimeMillis()
            if (!force && now - lastPull < 4000L) return
            lastPull = now

            pullSession(s)
            if (force || now - lastBulk > 15_000L) {
                lastBulk = now
                syncGroups(storage.current, a)
                syncUserState(storage.current, a)
                pushBulkAndPullSessions(storage.current, a)
            }
            setStatus(true)
        } catch (e: Exception) {
            setStatus(false, e.message ?: "Sync error")
        } finally {
            mutex.unlock()
        }
    }
}
