package com.example.chirp.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local reactive persistence mirroring chrome.storage.local for Chirp.
 * Shared seamlessly between MainActivity, BlockedActivity, and ChirpBlockerService.
 */
class ChirpStorage(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<ChirpState> = _state.asStateFlow()

    val current: ChirpState
        get() = _state.value

    fun reload() {
        synchronized(lock) {
            _state.value = loadState()
        }
    }

    fun update(transform: (ChirpState) -> ChirpState): ChirpState {
        synchronized(lock) {
            val next = transform(_state.value)
            saveState(next)
            _state.value = next
            return next
        }
    }

    private fun loadState(): ChirpState {
        val raw = prefs.getString(KEY_STATE, null) ?: return ChirpState()
        return try {
            val o = JSONObject(raw)
            val groups = if (o.has("groups")) parseGroups(o.getJSONArray("groups")) else ChirpState.defaultGroups()
            val session = if (o.isNull("session")) null else o.optJSONObject("session")?.let { s ->
                ActiveSession(
                    startedAt = s.optLong("startedAt", System.currentTimeMillis()),
                    endsAt = if (s.isNull("endsAt")) null else s.optLong("endsAt").takeIf { it > 0 }
                )
            }
            val log = if (o.has("log")) parseLog(o.getJSONArray("log")) else emptyList()
            val usage = if (o.has("usage")) parseUsage(o.getJSONObject("usage")) else emptyMap()
            val hourly = if (o.has("hourly")) parseHourly(o.getJSONObject("hourly")) else emptyMap()
            val auth = if (o.isNull("auth")) null else o.optJSONObject("auth")?.let { a ->
                val u = a.optJSONObject("user") ?: JSONObject()
                ChirpAuth(
                    mode = a.optString("mode", "demo"),
                    user = ChirpUser(
                        id = u.optString("id", ""),
                        email = u.optString("email", ""),
                        name = u.optString("name", "")
                    ),
                    accessToken = a.optString("accessToken", ""),
                    refreshToken = a.optString("refreshToken", ""),
                    expiresAt = a.optLong("expiresAt", 0L)
                )
            }
            val syncStatus = if (o.isNull("syncStatus")) null else o.optJSONObject("syncStatus")?.let { ss ->
                SyncStatus(
                    at = ss.optLong("at", 0L),
                    ok = ss.optBoolean("ok", false),
                    error = ss.optString("error", "")
                )
            }
            val emergency = o.optJSONObject("emergency")?.let { e ->
                EmergencyState(week = e.optString("week", ""), used = e.optInt("used", 0))
            } ?: EmergencyState()
            val settings = o.optJSONObject("settings")?.let { st ->
                ChirpSettings(
                    userName = st.optString("userName", ""),
                    pairedCardUid = st.optString("pairedCardUid", ""),
                    pairedCardLabel = st.optString("pairedCardLabel", "Chirp Card"),
                    tapCardToStart = st.optBoolean("tapCardToStart", true),
                    requireCardForSettings = st.optBoolean("requireCardForSettings", false)
                )
            } ?: ChirpSettings()

            ChirpState(
                groups = groups,
                session = session,
                log = log,
                usage = usage,
                hourly = hourly,
                nukeUntil = o.optLong("nukeUntil", 0L),
                auth = auth,
                syncStatus = syncStatus,
                syncPending = o.optBoolean("syncPending", false),
                nukePending = o.optBoolean("nukePending", false),
                groupsSig = if (o.isNull("groupsSig")) null else o.optString("groupsSig"),
                emergency = emergency,
                theme = o.optString("theme", "light"),
                settings = settings,
                cardUnlockCount = o.optInt("cardUnlockCount", 0),
                nukeCompletedCount = o.optInt("nukeCompletedCount", 0)
            )
        } catch (_: Exception) {
            ChirpState()
        }
    }

    private fun saveState(s: ChirpState) {
        val o = JSONObject()
        o.put("groups", JSONArray().apply {
            s.groups.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    if (g.limitMin == null) put("limitMin", JSONObject.NULL) else put("limitMin", g.limitMin)
                    put("sites", JSONArray(g.sites))
                    put("androidPackages", JSONArray(g.androidPackages))
                })
            }
        })
        if (s.session == null) {
            o.put("session", JSONObject.NULL)
        } else {
            o.put("session", JSONObject().apply {
                put("startedAt", s.session.startedAt)
                if (s.session.endsAt == null) put("endsAt", JSONObject.NULL) else put("endsAt", s.session.endsAt)
            })
        }
        o.put("log", JSONArray().apply {
            s.log.takeLast(500).forEach { e ->
                put(JSONObject().apply {
                    put("start", e.start)
                    put("end", e.end)
                    put("minutes", e.minutes)
                    put("source", e.source)
                })
            }
        })
        o.put("usage", JSONObject().apply {
            s.usage.forEach { (day, hostMap) ->
                put(day, JSONObject().apply {
                    hostMap.forEach { (host, sec) -> put(host, sec) }
                })
            }
        })
        o.put("hourly", JSONObject().apply {
            s.hourly.forEach { (day, hours) ->
                put(day, JSONArray().apply { hours.forEach { put(it) } })
            }
        })
        o.put("nukeUntil", s.nukeUntil)
        if (s.auth == null) {
            o.put("auth", JSONObject.NULL)
        } else {
            o.put("auth", JSONObject().apply {
                put("mode", s.auth.mode)
                put("user", JSONObject().apply {
                    put("id", s.auth.user.id)
                    put("email", s.auth.user.email)
                    put("name", s.auth.user.name)
                })
                put("accessToken", s.auth.accessToken)
                put("refreshToken", s.auth.refreshToken)
                put("expiresAt", s.auth.expiresAt)
            })
        }
        if (s.syncStatus == null) {
            o.put("syncStatus", JSONObject.NULL)
        } else {
            o.put("syncStatus", JSONObject().apply {
                put("at", s.syncStatus.at)
                put("ok", s.syncStatus.ok)
                put("error", s.syncStatus.error)
            })
        }
        o.put("syncPending", s.syncPending)
        o.put("nukePending", s.nukePending)
        if (s.groupsSig == null) o.put("groupsSig", JSONObject.NULL) else o.put("groupsSig", s.groupsSig)
        o.put("emergency", JSONObject().apply {
            put("week", s.emergency.week)
            put("used", s.emergency.used)
        })
        o.put("theme", s.theme)
        o.put("settings", JSONObject().apply {
            put("userName", s.settings.userName)
            put("pairedCardUid", s.settings.pairedCardUid)
            put("pairedCardLabel", s.settings.pairedCardLabel)
            put("tapCardToStart", s.settings.tapCardToStart)
            put("requireCardForSettings", s.settings.requireCardForSettings)
        })
        o.put("cardUnlockCount", s.cardUnlockCount)
        o.put("nukeCompletedCount", s.nukeCompletedCount)

        prefs.edit().putString(KEY_STATE, o.toString()).apply()
    }

    fun exportJson(s: ChirpState = current): String {
        val o = JSONObject()
        o.put("log", JSONArray().apply {
            s.log.forEach { e ->
                put(JSONObject().apply {
                    put("start", e.start)
                    put("end", e.end)
                    put("minutes", e.minutes)
                    put("source", e.source)
                })
            }
        })
        o.put("usage", JSONObject().apply {
            s.usage.forEach { (day, m) ->
                put(day, JSONObject().apply { m.forEach { (k, v) -> put(k, v) } })
            }
        })
        o.put("hourly", JSONObject().apply {
            s.hourly.forEach { (day, list) ->
                put(day, JSONArray().apply { list.forEach { put(it) } })
            }
        })
        o.put("groups", JSONArray().apply {
            s.groups.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id)
                    put("name", g.name)
                    if (g.limitMin == null) put("limitMin", JSONObject.NULL) else put("limitMin", g.limitMin)
                    put("sites", JSONArray(g.sites))
                    put("androidPackages", JSONArray(g.androidPackages))
                })
            }
        })
        return o.toString(2)
    }

    private fun parseGroups(arr: JSONArray): List<LimitGroup> = buildList {
        for (i in 0 until arr.length()) {
            val g = arr.optJSONObject(i) ?: continue
            val sites = buildList {
                val sa = g.optJSONArray("sites") ?: JSONArray()
                for (j in 0 until sa.length()) add(sa.optString(j))
            }
            val pkgs = buildList {
                val pa = g.optJSONArray("androidPackages") ?: JSONArray()
                for (j in 0 until pa.length()) add(pa.optString(j))
            }
            add(
                LimitGroup(
                    id = g.optString("id", "g$i"),
                    name = g.optString("name", "Group"),
                    limitMin = if (g.isNull("limitMin")) null else g.optInt("limitMin"),
                    sites = sites,
                    androidPackages = pkgs
                )
            )
        }
    }

    private fun parseLog(arr: JSONArray): List<FocusLogEntry> = buildList {
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            add(
                FocusLogEntry(
                    start = e.optLong("start"),
                    end = e.optLong("end"),
                    minutes = e.optInt("minutes"),
                    source = e.optString("source", "android")
                )
            )
        }
    }

    private fun parseUsage(obj: JSONObject): Map<String, Map<String, Double>> = buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val day = keys.next()
            val dObj = obj.optJSONObject(day) ?: continue
            val hostMap = mutableMapOf<String, Double>()
            val hKeys = dObj.keys()
            while (hKeys.hasNext()) {
                val h = hKeys.next()
                hostMap[h] = dObj.optDouble(h, 0.0)
            }
            put(day, hostMap)
        }
    }

    private fun parseHourly(obj: JSONObject): Map<String, List<Double>> = buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val day = keys.next()
            val arr = obj.optJSONArray(day) ?: continue
            put(day, List(24) { idx -> if (idx < arr.length()) arr.optDouble(idx, 0.0) else 0.0 })
        }
    }

    companion object {
        private const val PREFS_NAME = "chirp_prefs"
        private const val KEY_STATE = "chirp_state_v1"
    }
}
