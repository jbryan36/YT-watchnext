package com.ytwatchnext.tv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.json.JSONException

data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val intervalSec: Long,
    val expiresInSec: Long
)

data class Tokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSec: Long
)

object OAuthDeviceAuth {
    const val CLIENT_ID = "560570282316-1e995bd03ui5v5a1qgoj84lla86vqmns.apps.googleusercontent.com"
    const val CLIENT_SECRET = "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"
    const val SCOPE = "https://www.googleapis.com/auth/youtube"

    private const val DEVICE_CODE_URL = "https://oauth2.googleapis.com/device/code"
    private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
    private const val GRANT_DEVICE = "urn:ietf:params:oauth:grant-type:device_code"

    private val http = OkHttpClient()

    fun isConfigured(): Boolean = !CLIENT_ID.startsWith("PON_AQUI")

    suspend fun requestDeviceCode(): DeviceCode = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("client_id", CLIENT_ID)
            .add("scope", SCOPE)
            .build()
        val (code, j) = postRaw(DEVICE_CODE_URL, body)
        if (code !in 200..299) {
            throw IllegalStateException("Error Google (${j.optString("error")}): ${j.optString("error_description")}")
        }
        DeviceCode(
            deviceCode = j.getString("device_code"),
            userCode = j.getString("user_code"),
            verificationUrl = j.getString("verification_url"),
            intervalSec = j.optLong("interval", 5L),
            expiresInSec = j.optLong("expires_in", 1800L)
        )
    }

    suspend fun pollForTokens(dc: DeviceCode): Tokens {
        var intervalMs = dc.intervalSec * 1000
        val deadline = System.currentTimeMillis() + dc.expiresInSec * 1000
        while (System.currentTimeMillis() < deadline) {
            delay(intervalMs)
            val (code, j) = withContext(Dispatchers.IO) {
                val body = FormBody.Builder()
                    .add("client_id", CLIENT_ID)
                    .add("client_secret", CLIENT_SECRET)
                    .add("device_code", dc.deviceCode)
                    .add("grant_type", GRANT_DEVICE)
                    .build()
                postRaw(TOKEN_URL, body)
            }
            if (code in 200..299) {
                return Tokens(
                    accessToken = j.getString("access_token"),
                    refreshToken = j.optString("refresh_token").ifEmpty { null },
                    expiresInSec = j.optLong("expires_in", 3600L)
                )
            }
            when (val err = j.optString("error")) {
                "authorization_pending" -> Unit
                "slow_down" -> intervalMs += 5000L
                else -> throw IllegalStateException("OAuth: $err")
            }
        }
        throw IllegalStateException("El código caducó. Vuelve a empezar.")
    }

    suspend fun refresh(refreshToken: String): Tokens = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("client_id", CLIENT_ID)
            .add("client_secret", CLIENT_SECRET)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
            .build()
        val (code, j) = postRaw(TOKEN_URL, body)
        if (code !in 200..299) throw IllegalStateException("No se pudo renovar: ${j.optString("error")}")
        Tokens(j.getString("access_token"), null, j.optLong("expires_in", 3600L))
    }

        private fun postRaw(url: String, body: FormBody): Pair<Int, JSONObject> {
        val req = Request.Builder().url(url).post(body).build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val json = try {
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } catch (e: JSONException) {
              throw IllegalStateException("HTTP ${resp.code} en $url, respuesta no JSON: ${text.take(80)}")
            }
            return resp.code to json
        }
    }
}
