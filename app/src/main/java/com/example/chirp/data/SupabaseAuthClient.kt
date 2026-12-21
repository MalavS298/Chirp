package com.example.chirp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

sealed class AuthResult {
    data class Success(val auth: ChirpAuth) : AuthResult()
    data object NeedsEmailConfirmation : AuthResult()
    data class Error(val message: String, val status: Int = 0) : AuthResult()
}

class AuthApiException(override val message: String, val status: Int = 0) : Exception(message)

/**
 * Direct Kotlin port of chirp-extension/auth.js talking to Supabase Auth (GoTrue) over REST.
 */
class SupabaseAuthClient(private val storage: ChirpStorage) {
    private val baseUrl: String
        get() = ChirpConfig.SUPABASE_URL.trimEnd('/') + "/auth/v1"

    val configured: Boolean
        get() = ChirpConfig.SUPABASE_URL.isNotBlank() && ChirpConfig.SUPABASE_ANON_KEY.isNotBlank()

    private fun friendlyMessage(data: JSONObject, status: Int): String {
        val m = data.optString("error_description")
            .ifBlank { data.optString("msg") }
            .ifBlank { data.optString("message") }
            .ifBlank { data.optString("error") }
        return when {
            Regex("invalid login", RegexOption.IGNORE_CASE).containsMatchIn(m) ->
                "Wrong email or password."
            Regex("already (registered|exists)", RegexOption.IGNORE_CASE).containsMatchIn(m) ->
                "That email already has an account. Try signing in."
            Regex("not confirmed", RegexOption.IGNORE_CASE).containsMatchIn(m) ->
                "Please confirm your email first. We sent you a link."
            status == 429 || Regex("rate limit|too many", RegexOption.IGNORE_CASE).containsMatchIn(m) ->
                "Too many tries. Take a breather and try again soon."
            Regex("password", RegexOption.IGNORE_CASE).containsMatchIn(m) &&
                Regex("(short|least|weak|characters)", RegexOption.IGNORE_CASE).containsMatchIn(m) ->
                "That password is too weak. Try 8+ characters."
            Regex("valid email|invalid email", RegexOption.IGNORE_CASE).containsMatchIn(m) ->
                "That email doesn't look right."
            m.isNotBlank() -> m
            else -> "Something went wrong. Please try again."
        }
    }

    private suspend fun post(path: String, body: JSONObject? = null, token: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = try {
                (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("apikey", ChirpConfig.SUPABASE_ANON_KEY)
                    setRequestProperty("Authorization", "Bearer ${token ?: ChirpConfig.SUPABASE_ANON_KEY}")
                    doOutput = body != null
                }
            } catch (_: Exception) {
                throw AuthApiException("Can't reach the server. Check your connection.")
            }

            try {
                if (body != null) {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(body.toString())
                    }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } } ?: ""
                val json = try {
                    if (text.isNotBlank()) JSONObject(text) else JSONObject()
                } catch (_: Exception) {
                    JSONObject()
                }
                if (code !in 200..299) {
                    throw AuthApiException(friendlyMessage(json, code), code)
                }
                json
            } catch (e: AuthApiException) {
                throw e
            } catch (_: Exception) {
                throw AuthApiException("Can't reach the server. Check your connection.")
            } finally {
                conn.disconnect()
            }
        }

    private fun toAuth(d: JSONObject, fallbackName: String = ""): ChirpAuth {
        val userObj = d.optJSONObject("user") ?: JSONObject()
        val meta = userObj.optJSONObject("user_metadata")
        val name = meta?.optString("name").orEmpty().ifBlank { fallbackName }
        val expiresInSec = d.optLong("expires_in", 3600L)
        return ChirpAuth(
            mode = "supabase",
            user = ChirpUser(
                id = userObj.optString("id"),
                email = userObj.optString("email"),
                name = name
            ),
            accessToken = d.optString("access_token"),
            refreshToken = d.optString("refresh_token"),
            expiresAt = System.currentTimeMillis() + expiresInSec * 1000L
        )
    }

    private fun persist(auth: ChirpAuth): ChirpAuth {
        storage.update { s ->
            val nextSettings = if (auth.user.name.isNotBlank() && s.settings.userName.isBlank()) {
                s.settings.copy(userName = auth.user.name)
            } else s.settings
            s.copy(auth = auth, settings = nextSettings)
        }
        return auth
    }

    suspend fun signUp(name: String, email: String, password: String): AuthResult {
        if (!configured) {
            val auth = ChirpAuth(
                mode = "demo",
                user = ChirpUser("demo-${System.currentTimeMillis()}", email, name)
            )
            return AuthResult.Success(persist(auth))
        }
        return try {
            val body = JSONObject().apply {
                put("email", email)
                put("password", password)
                put("data", JSONObject().apply { put("name", name) })
            }
            val d = post("/signup", body)
            if (d.optString("access_token").isBlank()) {
                AuthResult.NeedsEmailConfirmation
            } else {
                AuthResult.Success(persist(toAuth(d, fallbackName = name)))
            }
        } catch (e: AuthApiException) {
            AuthResult.Error(e.message, e.status)
        }
    }

    suspend fun signIn(email: String, password: String): AuthResult {
        if (!configured) {
            val auth = ChirpAuth(
                mode = "demo",
                user = ChirpUser("demo-$email", email, ChirpHelpers.nameFromEmail(email))
            )
            return AuthResult.Success(persist(auth))
        }
        return try {
            val body = JSONObject().apply {
                put("email", email)
                put("password", password)
            }
            val d = post("/token?grant_type=password", body)
            AuthResult.Success(persist(toAuth(d)))
        } catch (e: AuthApiException) {
            AuthResult.Error(e.message, e.status)
        }
    }

    suspend fun recover(email: String): AuthResult {
        if (!configured) return AuthResult.NeedsEmailConfirmation
        return try {
            post("/recover", JSONObject().apply { put("email", email) })
            AuthResult.NeedsEmailConfirmation
        } catch (e: AuthApiException) {
            AuthResult.Error(e.message, e.status)
        }
    }

    suspend fun signOut() {
        val a = storage.current.auth
        if (a != null && a.mode == "supabase" && a.accessToken.isNotBlank()) {
            try {
                post("/logout", null, a.accessToken)
            } catch (_: Exception) {
                // ignore network failures on logout
            }
        }
        storage.update { s ->
            s.copy(
                auth = null,
                groupsSig = null,
                syncPending = false,
                nukePending = false,
                syncStatus = null
            )
        }
    }

    suspend fun refreshIfNeeded(force: Boolean = false) {
        val a = storage.current.auth ?: return
        if (a.mode != "supabase" || a.refreshToken.isBlank()) return
        if (!force && a.expiresAt - System.currentTimeMillis() > 5 * 60 * 1000L) return
        try {
            val d = post("/token?grant_type=refresh_token", JSONObject().apply {
                put("refresh_token", a.refreshToken)
            })
            val next = toAuth(d, fallbackName = a.user.name)
            storage.update { it.copy(auth = next) }
        } catch (e: AuthApiException) {
            if (e.status == 400 || e.status == 401) {
                storage.update { it.copy(auth = null) }
            }
        }
    }
}
