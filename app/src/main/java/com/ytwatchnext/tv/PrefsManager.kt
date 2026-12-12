package com.ytwatchnext.tv

import android.content.Context

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("yt_watch_next_prefs", Context.MODE_PRIVATE)

    var clientId: String
        get() = prefs.getString("client_id", "") ?: ""
        set(value) = prefs.edit().putString("client_id", value.trim()).apply()

    var clientSecret: String
        get() = prefs.getString("client_secret", "") ?: ""
        set(value) = prefs.edit().putString("client_secret", value.trim()).apply()

    var accessToken: String
        get() = prefs.getString("access_token", "") ?: ""
        set(value) = prefs.edit().putString("access_token", value).apply()

    var refreshToken: String
        get() = prefs.getString("refresh_token", "") ?: ""
        set(value) = prefs.edit().putString("refresh_token", value).apply()

    var tokenExpiry: Long
        get() = prefs.getLong("token_expiry", 0L)
        set(value) = prefs.edit().putLong("token_expiry", value).apply()

    var preferredPlayerPackage: String
        get() = prefs.getString("preferred_player", "") ?: ""
        set(value) = prefs.edit().putString("preferred_player", value).apply()

    var lastSyncTime: String
        get() = prefs.getString("last_sync", "Nunca") ?: "Nunca"
        set(value) = prefs.edit().putString("last_sync", value).apply()

    fun isLoggedIn(): Boolean = refreshToken.isNotEmpty() || accessToken.isNotEmpty()

    fun clearSession() {
        prefs.edit()
            .remove("access_token")
            .remove("refresh_token")
            .remove("token_expiry")
            .apply()
    }
}
