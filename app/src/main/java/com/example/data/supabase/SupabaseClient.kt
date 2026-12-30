package com.example.data.supabase

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SupabaseSession(
    val userId: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String
)

sealed interface SupabaseResult<out T> {
    data class Success<T>(val data: T) : SupabaseResult<T>
    data class Error(val message: String, val httpCode: Int? = null) : SupabaseResult<Nothing>
}

/**
 * Clean offline-safe Supabase client reading SUPABASE_URL and SUPABASE_ANON_KEY
 * from BuildConfig (injected via AI Studio Secrets / .env.example).
 * Safely reports isConfigured = false when keys are missing or placeholders so
 * the app runs in Local-Only mode without ever crashing.
 */
class SupabaseClient(
    private val baseUrl: String = BuildConfig.SUPABASE_URL.trim().trimEnd('/'),
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY.trim()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() &&
            (baseUrl.startsWith("https://") || baseUrl.startsWith("http://")) &&
            !baseUrl.contains("YOUR_SUPABASE_URL", ignoreCase = true) &&
            anonKey.isNotBlank() &&
            !anonKey.equals("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)

    suspend fun signInWithPassword(email: String, password: String): SupabaseResult<SupabaseSession> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                return@withContext SupabaseResult.Error("Supabase credentials are not configured.")
            }
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }.toString()

            val request = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=password")
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            executeAuthRequest(request, fallbackEmail = email.trim())
        }

    suspend fun signUp(email: String, password: String): SupabaseResult<SupabaseSession?> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                return@withContext SupabaseResult.Error("Supabase credentials are not configured.")
            }
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }.toString()

            val request = Request.Builder()
                .url("$baseUrl/auth/v1/signup")
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext SupabaseResult.Error(extractErrorMessage(bodyStr, response.code), response.code)
                    }
                    val json = JSONObject(bodyStr)
                    val accessToken = json.optString("access_token", "")
                    val refreshToken = json.optString("refresh_token", "")
                    val userObj = json.optJSONObject("user")
                    val userId = userObj?.optString("id").orEmpty()
                    val resolvedEmail = userObj?.optString("email").orEmpty().ifBlank { email.trim() }

                    if (accessToken.isNotBlank() && userId.isNotBlank()) {
                        SupabaseResult.Success(
                            SupabaseSession(
                                userId = userId,
                                email = resolvedEmail,
                                accessToken = accessToken,
                                refreshToken = refreshToken
                            )
                        )
                    } else {
                        // Email confirmation required by Supabase project settings
                        SupabaseResult.Success(null)
                    }
                }
            } catch (e: Exception) {
                SupabaseResult.Error(e.message ?: "Network error during sign-up.")
            }
        }

    suspend fun refreshSession(refreshToken: String, fallbackEmail: String): SupabaseResult<SupabaseSession> =
        withContext(Dispatchers.IO) {
            if (!isConfigured || refreshToken.isBlank()) {
                return@withContext SupabaseResult.Error("Session expired. Please sign in again.")
            }
            val payload = JSONObject().apply {
                put("refresh_token", refreshToken)
            }.toString()
            val request = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            executeAuthRequest(request, fallbackEmail = fallbackEmail)
        }

    suspend fun signOut(accessToken: String) = withContext(Dispatchers.IO) {
        if (!isConfigured || accessToken.isBlank()) return@withContext
        runCatching {
            val request = Request.Builder()
                .url("$baseUrl/auth/v1/logout")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $accessToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(request).execute().close()
        }
    }

    suspend fun fetchTableRows(
        tableName: String,
        accessToken: String,
        userId: String
    ): SupabaseResult<JSONArray> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext SupabaseResult.Error("Supabase not configured.")
        val encodedUserId = URLEncoder.encode(userId, "UTF-8")
        val request = Request.Builder()
            .url("$baseUrl/rest/v1/$tableName?user_id=eq.$encodedUserId&select=*")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Accept", "application/json")
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext SupabaseResult.Error(extractErrorMessage(bodyStr, response.code), response.code)
                }
                val arr = if (bodyStr.isBlank()) JSONArray() else JSONArray(bodyStr)
                SupabaseResult.Success(arr)
            }
        } catch (e: Exception) {
            SupabaseResult.Error(e.message ?: "Failed to fetch $tableName.")
        }
    }

    suspend fun upsertTableRows(
        tableName: String,
        accessToken: String,
        rows: JSONArray
    ): SupabaseResult<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext SupabaseResult.Error("Supabase not configured.")
        if (rows.length() == 0) return@withContext SupabaseResult.Success(Unit)

        val request = Request.Builder()
            .url("$baseUrl/rest/v1/$tableName")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(rows.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext SupabaseResult.Error(extractErrorMessage(bodyStr, response.code), response.code)
                }
                SupabaseResult.Success(Unit)
            }
        } catch (e: Exception) {
            SupabaseResult.Error(e.message ?: "Failed to sync $tableName.")
        }
    }

    private fun executeAuthRequest(request: Request, fallbackEmail: String): SupabaseResult<SupabaseSession> {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return SupabaseResult.Error(extractErrorMessage(bodyStr, response.code), response.code)
                }
                val json = JSONObject(bodyStr)
                val accessToken = json.optString("access_token", "")
                val refreshToken = json.optString("refresh_token", "")
                val userObj = json.optJSONObject("user")
                val userId = userObj?.optString("id").orEmpty()
                val resolvedEmail = userObj?.optString("email").orEmpty().ifBlank { fallbackEmail }
                if (accessToken.isBlank() || userId.isBlank()) {
                    return SupabaseResult.Error("Incomplete auth response from Supabase.")
                }
                SupabaseResult.Success(
                    SupabaseSession(
                        userId = userId,
                        email = resolvedEmail,
                        accessToken = accessToken,
                        refreshToken = refreshToken
                    )
                )
            }
        } catch (e: Exception) {
            SupabaseResult.Error(e.message ?: "Network error connecting to Supabase.")
        }
    }

    private fun extractErrorMessage(body: String, code: Int): String {
        return runCatching {
            val obj = JSONObject(body)
            obj.optString("error_description")
                .ifBlank { obj.optString("msg") }
                .ifBlank { obj.optString("message") }
                .ifBlank { obj.optString("error") }
                .ifBlank { "Request failed (HTTP $code)" }
        }.getOrDefault("Request failed (HTTP $code)")
    }
}
