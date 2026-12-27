package com.ytwatchnext.tv

import android.content.Context

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("yt_watch_next_prefs", Context.MODE_PRIVATE)

    var accessToken: String
        get() = prefs.getString("access_token", "") ?: ""
        set(value) = prefs.edit().putString("access_token", value).apply()

    var refreshToken: String
        get() = prefs.getString("refresh_token", "") ?: ""
        set(value) = prefs.edit().putString("refresh_token", value).apply()

    var tokenExpiry: Long
        get() = prefs.getLong("token_expiry", 0L)
        set(value) = prefs.edit().putLong("token_expiry", value).apply()

    var lastSyncTime: String
        get() = prefs.getString("last_sync", "Nunca") ?: "Nunca"
        set(value) = prefs.edit().putString("last_sync", value).apply()

    var lastSentJson: String
        get() = prefs.getString("last_sent", "[]") ?: "[]"
        set(value) = prefs.edit().putString("last_sent", value).apply()

    var hiddenIds: Set<String>
        get() = prefs.getStringSet("hidden_ids", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("hidden_ids", value).apply()

    var pinnedIds: Set<String>
        get() = prefs.getStringSet("pinned_ids", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("pinned_ids", value).apply()

    var tmdbKey: String
        get() = prefs.getString("tmdb_key", "") ?: ""
        set(value) = prefs.edit().putString("tmdb_key", value.trim()).apply()

    var addonUrl: String
        get() = prefs.getString("addon_url", "") ?: ""
        set(value) = prefs.edit().putString("addon_url", value.trim()).apply()

    var addonUrl1: String
        get() = prefs.getString("addon_url_1", "") ?: ""
        set(value) = prefs.edit().putString("addon_url_1", value.trim()).apply()

    var preferredPlayerPackage: String?
        get() = prefs.getString("preferred_player_package", null)
        set(value) {
            if (value.isNullOrBlank() || value == "AUTO") {
                prefs.edit().remove("preferred_player_package").apply()
            } else {
                prefs.edit().putString("preferred_player_package", value).apply()
            }
        }

    fun isLoggedIn(): Boolean = refreshToken.isNotEmpty() || accessToken.isNotEmpty()

    fun clearSession() {
        prefs.edit().remove("access_token").remove("refresh_token").remove("token_expiry").apply()
    }
}
